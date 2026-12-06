package br.com.coreplugins.server.admin;

import br.com.coreplugins.server.config.LicenseProperties;
import br.com.coreplugins.server.model.Customer;
import br.com.coreplugins.server.repo.CustomerRepository;
import br.com.coreplugins.server.store.security.CaptchaService;
import br.com.coreplugins.server.store.security.LoginRateLimiter;
import br.com.coreplugins.server.store.security.PasswordHasher;
import br.com.coreplugins.server.store.security.SecurityAlerts;
import br.com.coreplugins.server.store.security.TokenService;
import br.com.coreplugins.server.web.ApiException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.util.Locale;
import java.util.OptionalLong;

/**
 * Login do painel em duas etapas: (1) e-mail + senha → "desafio" de 5 min; (2) código do app de autenticação → sessão
 * de 1 h. Na primeira vez, a etapa 1 devolve o segredo para cadastrar no app (step=enroll) e a etapa 2 confirma.
 */
@Service
public class AdminAuthService {

    private static final Logger log = LoggerFactory.getLogger(AdminAuthService.class);
    private static final String ISSUER = "CorePlugins";

    /** Campos que não se aplicam ao passo ficam nulos. {@code step}: totp | enroll | done. */
    public record AuthResult(String step, String challenge, String secret, String otpauthUri,
                             String token, Long expiresAt, String name, String email) {
    }

    private final CustomerRepository customers;
    private final TokenService tokens;
    private final LoginRateLimiter limiter;
    private final LicenseProperties props;
    private final CaptchaService captcha;
    private final SecurityAlerts alerts;

    /** Admin é mais sensível que a loja: o CAPTCHA entra mais cedo (2 falhas na conta ou 3 no IP). */
    private static final int CAPTCHA_AFTER_FAILS = 2;
    private static final int CAPTCHA_AFTER_IP_FAILS = 3;

    public AdminAuthService(CustomerRepository customers, TokenService tokens, LoginRateLimiter limiter,
                            LicenseProperties props, CaptchaService captcha, SecurityAlerts alerts) {
        this.customers = customers;
        this.tokens = tokens;
        this.limiter = limiter;
        this.props = props;
        this.captcha = captcha;
        this.alerts = alerts;
    }

    public AuthResult login(String email, String password, String captchaToken, String clientIp) {
        String e = email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
        String emailKey = "adminlogin-email:" + e;
        // Falhas por IP (todas as contas). Não zera no sucesso.
        String failIpKey = "adminloginfail-ip:" + clientIp;
        // CAPTCHA após poucas falhas. Sem token válido a tentativa é recusada ANTES de contar: um robô sem CAPTCHA
        // não consegue nem acumular falhas para travar o login do dono (o lockout por e-mail abaixo é um DoS em potencial).
        if (captchaNeeded(emailKey, failIpKey) && !captcha.verify(captchaToken, clientIp)) {
            throw captchaRequired();
        }
        // Limite por IP (conta toda tentativa) e por e-mail (conta só as falhas): barra tanto quem martela uma
        // conta de vários IPs quanto quem testa várias contas de um IP só.
        if (!limiter.allow("adminlogin:" + clientIp)) {
            alertBlocked(clientIp, e);
            throw tooMany();
        }
        if (limiter.blocked(emailKey)) {
            alertBlocked(clientIp, e);
            throw tooMany();
        }
        Customer c = e.isEmpty() ? null : customers.findByEmailIgnoreCase(e).orElse(null);
        String stored = c == null ? PasswordHasher.dummy() : c.getPasswordHash();
        boolean passwordOk = PasswordHasher.verify(password == null ? "" : password, stored);
        // Mesma resposta para "não existe", "senha errada" e "não é admin": não revela quais contas são de admin.
        if (!passwordOk || c == null || !c.isAdmin()) {
            limiter.allow(emailKey);
            limiter.allow(failIpKey, 100);
            log.warn("Login de admin recusado: {} (ip {})", e, clientIp);
            int fails = limiter.count(emailKey);
            int ipFails = limiter.count(failIpKey);
            if (c != null && c.isAdmin()) {
                // Alguém acertou o e-mail de uma conta ADMIN: o aviso sai já na primeira falha. O alerta (e só ele)
                // sabe disso; a resposta ao cliente continua igual à de "conta inexistente".
                alerts.notify(SecurityAlerts.Level.WARN, "admin-badpw:" + clientIp, "Senha incorreta numa conta ADMIN",
                        "IP", clientIp, "Conta", SecurityAlerts.maskEmail(e), "Falhas (conta/IP)", fails + " / " + ipFails);
            } else if (fails >= 3 || ipFails >= 5) {
                alerts.notify(SecurityAlerts.Level.WARN, "admin-fails:" + clientIp, "Várias falhas no login do painel",
                        "IP", clientIp, "Conta", SecurityAlerts.maskEmail(e), "Falhas (conta/IP)", fails + " / " + ipFails);
            }
            throw new ApiException(HttpStatus.UNAUTHORIZED, "E-mail ou senha incorretos.",
                    captchaNeeded(emailKey, failIpKey) ? "captcha_required" : null);
        }
        limiter.reset(emailKey);

        if (!props.adminRequire2fa()) {
            return session(c, clientIp);
        }
        String challenge = tokens.issueChallenge(c.getId());
        if (c.isTotpEnabled()) {
            return new AuthResult("totp", challenge, null, null, null, null, null, null);
        }
        if (c.getTotpSecret() == null) {
            c.setTotpSecret(Totp.newSecret());
            customers.save(c);
        }
        return new AuthResult("enroll", challenge, c.getTotpSecret(),
                Totp.uri(ISSUER, c.getEmail(), c.getTotpSecret()), null, null, null, null);
    }

    public AuthResult verify(String challenge, String code, String clientIp) {
        OptionalLong id = tokens.verifyChallenge(challenge);
        if (id.isEmpty()) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "O login expirou. Entre de novo com e-mail e senha.");
        }
        String userKey = "admin2fa:" + id.getAsLong();
        String ipKey = "admin2fa-ip:" + clientIp;
        if (limiter.blocked(userKey) || limiter.blocked(ipKey)) {
            alerts.notify(SecurityAlerts.Level.CRITICAL, "admin2fa-block:" + clientIp,
                    "2FA do admin bloqueado por excesso de tentativas", "IP", clientIp, "Conta (id)", String.valueOf(id.getAsLong()));
            throw tooMany();
        }
        Customer c = customers.findById(id.getAsLong()).orElse(null);
        if (c == null || !c.isAdmin() || c.getTotpSecret() == null) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "O login expirou. Entre de novo com e-mail e senha.");
        }
        long step = Totp.verify(c.getTotpSecret(), code, System.currentTimeMillis(), c.getTotpLastStep());
        if (step < 0) {
            limiter.allow(userKey);
            limiter.allow(ipKey);
            log.warn("Código 2FA inválido para admin {} (ip {})", c.getEmail(), clientIp);
            // A senha JÁ foi aceita para chegar aqui: 2FA errado é o sinal mais forte de credencial vazada.
            alerts.notify(SecurityAlerts.Level.CRITICAL, "admin2fa-bad:" + clientIp, 120_000L,
                    "2FA inválido no painel (a senha foi aceita!)", "IP", clientIp,
                    "Conta", SecurityAlerts.maskEmail(c.getEmail()));
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Código inválido ou já usado. Espere o próximo código.");
        }
        c.setTotpLastStep(step);
        c.setTotpEnabled(true);
        customers.save(c);
        limiter.reset(userKey);
        return session(c, clientIp);
    }

    /** "Sair do painel": derruba TODAS as sessões desta conta (painel e site), em qualquer navegador. */
    public void logout(long adminId) {
        customers.findById(adminId).ifPresent(c -> {
            c.revokeSessions();
            customers.save(c);
            log.info("Admin {} saiu do painel; sessões revogadas", c.getEmail());
        });
    }

    private boolean captchaNeeded(String emailKey, String failIpKey) {
        return captcha.enabled()
                && (limiter.count(emailKey) >= CAPTCHA_AFTER_FAILS || limiter.count(failIpKey) >= CAPTCHA_AFTER_IP_FAILS);
    }

    private static ApiException captchaRequired() {
        return new ApiException(HttpStatus.PRECONDITION_REQUIRED, "Confirme que você não é um robô para continuar.",
                "captcha_required");
    }

    private void alertBlocked(String clientIp, String email) {
        alerts.notify(SecurityAlerts.Level.WARN, "admin-block:" + clientIp, "Login do painel bloqueado por excesso de tentativas",
                "IP", clientIp, "Conta", SecurityAlerts.maskEmail(email));
    }

    private AuthResult session(Customer c, String clientIp) {
        long exp = System.currentTimeMillis() + TokenService.ADMIN_TTL_MILLIS;
        log.info("Admin {} entrou no painel", c.getEmail());
        // Sem cooldown: todo login de admin avisa. Se não foi você, é o alerta que importa.
        alerts.notify(SecurityAlerts.Level.INFO, null, "Admin entrou no painel",
                "IP", clientIp, "Conta", SecurityAlerts.maskEmail(c.getEmail()));
        return new AuthResult("done", null, null, null, tokens.issueAdmin(c.getId(), c.getSessionVersion()), exp, c.getName(), c.getEmail());
    }

    private static ApiException tooMany() {
        return new ApiException(HttpStatus.TOO_MANY_REQUESTS, "Muitas tentativas. Aguarde alguns minutos.");
    }
}
