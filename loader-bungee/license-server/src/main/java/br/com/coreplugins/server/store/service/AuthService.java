package br.com.coreplugins.server.store.service;

import br.com.coreplugins.server.model.Customer;
import br.com.coreplugins.server.repo.CustomerRepository;
import br.com.coreplugins.server.store.security.CaptchaService;
import br.com.coreplugins.server.store.security.LoginRateLimiter;
import br.com.coreplugins.server.store.security.PasswordHasher;
import br.com.coreplugins.server.store.security.SecurityAlerts;
import br.com.coreplugins.server.store.security.TokenService;
import br.com.coreplugins.server.web.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.util.Locale;
import java.util.regex.Pattern;

@Service
public class AuthService {

    public record Session(String token, Long id, String name, String email) {
    }

    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]{1,64}@[^@\\s]{1,255}\\.[^@\\s]{2,}$");

    private final CustomerRepository customers;
    private final TokenService tokens;
    private final LoginRateLimiter limiter;
    private final CaptchaService captcha;
    private final SecurityAlerts alerts;

    /** A partir de quantas tentativas sem sucesso (mesmo IP + e-mail) o login passa a exigir CAPTCHA. */
    private static final int CAPTCHA_AFTER_FAILS = 3;
    /** Idem, somando todas as contas tentadas pelo mesmo IP (credential stuffing). */
    private static final int CAPTCHA_AFTER_IP_FAILS = 6;
    /** A partir daqui o dono recebe um alerta de "várias falhas" (por conta ou por IP). */
    private static final int ALERT_AFTER_FAILS = 5;
    private static final int ALERT_AFTER_IP_FAILS = 10;

    public AuthService(CustomerRepository customers, TokenService tokens, LoginRateLimiter limiter,
                       CaptchaService captcha, SecurityAlerts alerts) {
        this.customers = customers;
        this.tokens = tokens;
        this.limiter = limiter;
        this.captcha = captcha;
        this.alerts = alerts;
    }

    public Session register(String name, String email, String password, String clientIp) {
        if (!limiter.allow("reg:" + clientIp)) {
            alerts.notify(SecurityAlerts.Level.WARN, "reg-block:" + clientIp,
                    "Cadastro bloqueado por excesso de tentativas", "IP", clientIp);
            throw tooMany();
        }
        String n = name == null ? "" : name.trim();
        String e = normalize(email);
        if (n.length() < 2 || n.length() > 80) {
            throw ApiException.bad("Informe seu nome (2 a 80 caracteres).");
        }
        if (!EMAIL.matcher(e).matches()) {
            throw ApiException.bad("E-mail inválido.");
        }
        if (password == null || password.length() < 8 || password.length() > 128) {
            throw ApiException.bad("A senha precisa ter de 8 a 128 caracteres.");
        }
        if (customers.findByEmailIgnoreCase(e).isPresent()) {
            throw ApiException.bad("Este e-mail já está cadastrado. Entre na sua conta.");
        }
        Customer c = new Customer(n, e);
        c.setPasswordHash(PasswordHasher.hash(password));
        c = customers.save(c);
        return session(c);
    }

    public Session login(String email, String password, String captchaToken, String clientIp) {
        String e = normalize(email);
        String key = "login:" + clientIp + ":" + e;
        // Falhas por IP (todas as contas). Não zera no sucesso: senão quem tem uma conta própria "limpa" o contador.
        String failIpKey = "loginfail-ip:" + clientIp;
        // CAPTCHA só depois de algumas falhas: quem acerta de primeira nunca vê. Sem token válido a tentativa nem
        // chega à conferência de senha (e não gasta o limite abaixo), então robô sem CAPTCHA não avança.
        if (captchaNeeded(key, failIpKey) && !captcha.verify(captchaToken, clientIp)) {
            throw captchaRequired();
        }
        // Limite por IP+e-mail (brute-force numa conta, 8/10min) e por IP sozinho, mais folgado (credential
        // stuffing contra várias contas) para não travar redes compartilhadas (NAT, escritório, café).
        if (!limiter.allow("loginip:" + clientIp, 40) || !limiter.allow(key)) {
            alerts.notify(SecurityAlerts.Level.WARN, "login-block:" + clientIp,
                    "Login da loja bloqueado por excesso de tentativas",
                    "IP", clientIp, "Conta", SecurityAlerts.maskEmail(e));
            throw tooMany();
        }
        Customer c = customers.findByEmailIgnoreCase(e).orElse(null);
        String stored = c == null ? PasswordHasher.dummy() : c.getPasswordHash();
        boolean ok = PasswordHasher.verify(password == null ? "" : password, stored) && c != null;
        if (!ok) {
            limiter.allow(failIpKey, 100);
            int fails = limiter.count(key);
            int ipFails = limiter.count(failIpKey);
            if (fails >= ALERT_AFTER_FAILS || ipFails >= ALERT_AFTER_IP_FAILS) {
                alerts.notify(SecurityAlerts.Level.WARN, "login-fails:" + clientIp, "Várias falhas de login na loja",
                        "IP", clientIp, "Conta", SecurityAlerts.maskEmail(e),
                        "Falhas (conta/IP)", fails + " / " + ipFails);
            }
            // Avisa o site (code) que a PRÓXIMA tentativa pede CAPTCHA, para o widget já aparecer.
            throw new ApiException(HttpStatus.UNAUTHORIZED, "E-mail ou senha incorretos.",
                    captchaNeeded(key, failIpKey) ? "captcha_required" : null);
        }
        limiter.reset(key);
        return session(c);
    }

    private boolean captchaNeeded(String key, String failIpKey) {
        return captcha.enabled()
                && (limiter.count(key) >= CAPTCHA_AFTER_FAILS || limiter.count(failIpKey) >= CAPTCHA_AFTER_IP_FAILS);
    }

    private static ApiException captchaRequired() {
        return new ApiException(HttpStatus.PRECONDITION_REQUIRED, "Confirme que você não é um robô para continuar.",
                "captcha_required");
    }

    public Customer require(long id) {
        return customers.findById(id).orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Sessão inválida."));
    }

    private Session session(Customer c) {
        return new Session(tokens.issue(c.getId(), c.getSessionVersion()), c.getId(), c.getName(), c.getEmail());
    }

    /** "Sair": derruba todos os tokens desta conta, inclusive os de outros navegadores. */
    public void logout(long id) {
        Customer c = require(id);
        c.revokeSessions();
        customers.save(c);
    }

    /**
     * Troca a senha conferindo a atual. Derruba todas as sessões antigas e devolve uma sessão nova para quem trocou
     * continuar logado.
     */
    public Session changePassword(long id, String current, String next, String clientIp) {
        String key = "chpass:" + id;
        if (!limiter.allow(key) || !limiter.allow("chpass-ip:" + clientIp)) {
            throw tooMany();
        }
        Customer c = require(id);
        if (c.getPasswordHash() == null || !PasswordHasher.verify(current == null ? "" : current, c.getPasswordHash())) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Senha atual incorreta.");
        }
        int min = c.isAdmin() ? 12 : 8;
        if (next == null || next.length() < min || next.length() > 128) {
            throw ApiException.bad("A nova senha precisa ter de " + min + " a 128 caracteres.");
        }
        c.setPasswordHash(PasswordHasher.hash(next));
        c.revokeSessions();
        c = customers.save(c);
        limiter.reset(key);
        return session(c);
    }

    private static String normalize(String email) {
        return email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
    }

    private static ApiException tooMany() {
        return new ApiException(HttpStatus.TOO_MANY_REQUESTS, "Muitas tentativas. Aguarde alguns minutos.");
    }
}