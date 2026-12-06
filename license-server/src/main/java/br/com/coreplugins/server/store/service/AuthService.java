package br.com.coreplugins.server.store.service;

import br.com.coreplugins.server.model.Customer;
import br.com.coreplugins.server.model.EmailVerificationToken;
import br.com.coreplugins.server.model.PasswordResetToken;
import br.com.coreplugins.server.repo.CustomerRepository;
import br.com.coreplugins.server.repo.EmailVerificationTokenRepository;
import br.com.coreplugins.server.repo.PasswordResetTokenRepository;
import br.com.coreplugins.server.store.StoreProperties;
import br.com.coreplugins.server.store.security.CaptchaService;
import br.com.coreplugins.server.store.security.LoginRateLimiter;
import br.com.coreplugins.server.store.security.PasswordHasher;
import br.com.coreplugins.server.store.security.ResendMailer;
import br.com.coreplugins.server.store.security.SecurityAlerts;
import br.com.coreplugins.server.store.security.TokenService;
import br.com.coreplugins.server.web.ApiException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.Locale;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {
   private static final Logger log = LoggerFactory.getLogger(AuthService.class);
   private static final Pattern EMAIL = Pattern.compile("^[^@\\s]{1,64}@[^@\\s]{1,255}\\.[^@\\s]{2,}$");
   private final CustomerRepository customers;
   private final TokenService tokens;
   private final LoginRateLimiter limiter;
   private final CaptchaService captcha;
   private final SecurityAlerts alerts;
   private final PasswordResetTokenRepository resetTokens;
   private final EmailVerificationTokenRepository verifyTokens;
   private final ResendMailer mailer;
   private final String publicUrl;
   private final SecureRandom random = new SecureRandom();
   private static final int CAPTCHA_AFTER_FAILS = 3;
   private static final int CAPTCHA_AFTER_IP_FAILS = 6;
   private static final int ALERT_AFTER_FAILS = 5;
   private static final int ALERT_AFTER_IP_FAILS = 10;
   private static final long RESET_TOKEN_TTL_MINUTES = 30L;
   private static final long VERIFY_TOKEN_TTL_HOURS = 24L;

   public AuthService(CustomerRepository customers, TokenService tokens, LoginRateLimiter limiter, CaptchaService captcha, SecurityAlerts alerts, PasswordResetTokenRepository resetTokens, EmailVerificationTokenRepository verifyTokens, ResendMailer mailer, StoreProperties store) {
      this.customers = customers;
      this.tokens = tokens;
      this.limiter = limiter;
      this.captcha = captcha;
      this.alerts = alerts;
      this.resetTokens = resetTokens;
      this.verifyTokens = verifyTokens;
      this.mailer = mailer;
      this.publicUrl = store.publicUrl() == null ? "" : store.publicUrl().replaceAll("/+$", "");
   }

   @Transactional
   public Registered register(String name, String email, String password, String clientIp) {
      if (!this.limiter.allow("reg:" + clientIp)) {
         this.alerts.notify(SecurityAlerts.Level.WARN, "reg-block:" + clientIp, "Cadastro bloqueado por excesso de tentativas", "IP", clientIp);
         throw tooMany();
      } else {
         String n = name == null ? "" : name.trim();
         String e = normalize(email);
         if (n.length() >= 2 && n.length() <= 80) {
            if (!EMAIL.matcher(e).matches()) {
               throw ApiException.bad("E-mail inválido.");
            } else if (password != null && password.length() >= 8 && password.length() <= 128) {
               Customer existing = this.customers.findByEmailIgnoreCase(e).orElse(null);
               if (existing != null) {
                  if (!existing.isEmailVerified()) {
                     throw new ApiException(HttpStatus.CONFLICT, "Este e-mail já foi cadastrado, mas ainda não foi confirmado. Reenvie o e-mail de confirmação.", "email_not_verified");
                  } else {
                     throw ApiException.bad("Este e-mail já está cadastrado. Entre na sua conta.");
                  }
               } else {
                  Customer c = new Customer(n, e);
                  c.setPasswordHash(PasswordHasher.hash(password));
                  c.setEmailVerified(false);
                  c = this.customers.save(c);
                  this.sendVerification(c);
                  return new Registered(true, c.getEmail());
               }
            } else {
               throw ApiException.bad("A senha precisa ter de 8 a 128 caracteres.");
            }
         } else {
            throw ApiException.bad("Informe seu nome (2 a 80 caracteres).");
         }
      }
   }

   private void sendVerification(Customer c) {
      this.verifyTokens.deleteByCustomerId(c.getId());
      byte[] raw = new byte[32];
      this.random.nextBytes(raw);
      String rawToken = Base64.getUrlEncoder().withoutPadding().encodeToString(raw);
      this.verifyTokens.save(new EmailVerificationToken(c.getId(), sha256(rawToken), Instant.now().plus(24L, ChronoUnit.HOURS)));
      String link = this.publicUrl + "/#/confirmar-email/" + rawToken;
      String var10000 = escapeHtml(c.getName());
      String html = "<p>Olá, " + var10000 + "!</p><p>Falta só um passo para ativar sua conta na CorePlugins.</p><p><a href=\"" + link + "\">Clique aqui para confirmar seu e-mail</a> (válido por 24 horas).</p><p>Se você não criou essa conta, pode ignorar este e-mail.</p>";
      if (!this.mailer.send(c.getEmail(), "Confirme seu e-mail — CorePlugins", html) && !this.mailer.enabled()) {
         log.warn("[DEV] Resend desligado. Link de confirmação de {}: {}", SecurityAlerts.maskEmail(c.getEmail()), link);
      }

   }

   @Transactional
   public void resendVerification(String email, String clientIp) {
      String e = normalize(email);
      if (this.limiter.allow("verify-ip:" + clientIp, 20) && this.limiter.allow("verify:" + clientIp + ":" + e, 3)) {
         if (EMAIL.matcher(e).matches()) {
            Customer c = this.customers.findByEmailIgnoreCase(e).orElse(null);
            if (c != null && !c.isEmailVerified()) {
               this.sendVerification(c);
            }
         }
      } else {
         throw tooMany();
      }
   }

   @Transactional
   public void verifyEmail(String rawToken, String clientIp) {
      if (!this.limiter.allow("verifytok-ip:" + clientIp, 30)) {
         throw tooMany();
      } else if (rawToken != null && !rawToken.isBlank()) {
         EmailVerificationToken t = this.verifyTokens.findByTokenHash(sha256(rawToken)).orElse(null);
         if (t != null && t.isValid(Instant.now())) {
            Customer c = this.customers.findById(t.getCustomerId()).orElse(null);
            if (c == null) {
               throw invalidVerifyToken();
            } else {
               t.markUsed();
               this.verifyTokens.save(t);
               c.setEmailVerified(true);
               this.customers.save(c);
            }
         } else {
            throw invalidVerifyToken();
         }
      } else {
         throw invalidVerifyToken();
      }
   }

   private static ApiException invalidVerifyToken() {
      return ApiException.bad("Link inválido ou expirado. Peça um novo e-mail de confirmação na tela de login.");
   }

   public Session login(String email, String password, String captchaToken, String clientIp) {
      String e = normalize(email);
      String key = "login:" + clientIp + ":" + e;
      String failIpKey = "loginfail-ip:" + clientIp;
      if (this.captchaNeeded(key, failIpKey) && !this.captcha.verify(captchaToken, clientIp)) {
         throw captchaRequired();
      } else if (this.limiter.allow("loginip:" + clientIp, 40) && this.limiter.allow(key)) {
         Customer c = this.customers.findByEmailIgnoreCase(e).orElse(null);
         String stored = c == null ? PasswordHasher.dummy() : c.getPasswordHash();
         boolean ok = PasswordHasher.verify(password == null ? "" : password, stored) && c != null;
         if (ok) {
            this.limiter.reset(key);
            if (!c.isEmailVerified()) {
               throw new ApiException(HttpStatus.FORBIDDEN, "Confirme seu e-mail para entrar. Enviamos um link para " + c.getEmail() + ".", "email_not_verified");
            } else {
               return this.session(c);
            }
         } else {
            this.limiter.allow(failIpKey, 100);
            int fails = this.limiter.count(key);
            int ipFails = this.limiter.count(failIpKey);
            if (fails >= 5 || ipFails >= 10) {
               this.alerts.notify(SecurityAlerts.Level.WARN, "login-fails:" + clientIp, "Várias falhas de login na loja", "IP", clientIp, "Conta", SecurityAlerts.maskEmail(e), "Falhas (conta/IP)", fails + " / " + ipFails);
            }

            throw new ApiException(HttpStatus.UNAUTHORIZED, "E-mail ou senha incorretos.", this.captchaNeeded(key, failIpKey) ? "captcha_required" : null);
         }
      } else {
         this.alerts.notify(SecurityAlerts.Level.WARN, "login-block:" + clientIp, "Login da loja bloqueado por excesso de tentativas", "IP", clientIp, "Conta", SecurityAlerts.maskEmail(e));
         throw tooMany();
      }
   }

   private boolean captchaNeeded(String key, String failIpKey) {
      return this.captcha.enabled() && (this.limiter.count(key) >= 3 || this.limiter.count(failIpKey) >= 6);
   }

   private static ApiException captchaRequired() {
      return new ApiException(HttpStatus.PRECONDITION_REQUIRED, "Confirme que você não é um robô para continuar.", "captcha_required");
   }

   public Customer require(long id) {
      return this.customers.findById(id).orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Sessão inválida."));
   }

   private Session session(Customer c) {
      return new Session(this.tokens.issue(c.getId(), c.getSessionVersion()), c.getId(), c.getName(), c.getEmail());
   }

   public void logout(long id) {
      Customer c = this.require(id);
      c.revokeSessions();
      this.customers.save(c);
   }

   public Session changePassword(long id, String current, String next, String clientIp) {
      String key = "chpass:" + id;
      if (this.limiter.allow(key) && this.limiter.allow("chpass-ip:" + clientIp)) {
         Customer c = this.require(id);
         if (c.getPasswordHash() != null && PasswordHasher.verify(current == null ? "" : current, c.getPasswordHash())) {
            int min = c.isAdmin() ? 12 : 8;
            if (next != null && next.length() >= min && next.length() <= 128) {
               c.setPasswordHash(PasswordHasher.hash(next));
               c.revokeSessions();
               c = this.customers.save(c);
               this.limiter.reset(key);
               return this.session(c);
            } else {
               throw ApiException.bad("A nova senha precisa ter de " + min + " a 128 caracteres.");
            }
         } else {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Senha atual incorreta.");
         }
      } else {
         throw tooMany();
      }
   }

   @Transactional
   public void forgotPassword(String email, String clientIp) {
      String e = normalize(email);
      String key = "forgot:" + clientIp + ":" + e;
      if (this.limiter.allow("forgot-ip:" + clientIp, 20) && this.limiter.allow(key)) {
         if (EMAIL.matcher(e).matches()) {
            Customer c = this.customers.findByEmailIgnoreCase(e).orElse(null);
            if (c != null && !c.isAdmin()) {
               this.resetTokens.deleteByCustomerId(c.getId());
               byte[] raw = new byte[32];
               this.random.nextBytes(raw);
               String rawToken = Base64.getUrlEncoder().withoutPadding().encodeToString(raw);
               PasswordResetToken prt = new PasswordResetToken(c.getId(), sha256(rawToken), Instant.now().plus(30L, ChronoUnit.MINUTES));
               this.resetTokens.save(prt);
               String link = this.publicUrl + "/#/reset-senha/" + rawToken;
               String var10000 = escapeHtml(c.getName());
               String html = "<p>Olá, " + var10000 + "!</p><p>Recebemos um pedido para redefinir a senha da sua conta na CorePlugins.</p><p><a href=\"" + link + "\">Clique aqui para criar uma nova senha</a> (válido por 30 minutos).</p><p>Se você não pediu isso, pode ignorar este e-mail — sua senha continua a mesma.</p>";
               this.mailer.send(c.getEmail(), "Redefinir sua senha — CorePlugins", html);
            }
         }
      } else {
         this.alerts.notify(SecurityAlerts.Level.WARN, "forgot-block:" + clientIp, "Pedido de reset de senha bloqueado por excesso de tentativas", "IP", clientIp);
         throw tooMany();
      }
   }

   @Transactional
   public Session resetPassword(String rawToken, String next, String clientIp) {
      if (!this.limiter.allow("resetpw-ip:" + clientIp, 20)) {
         throw tooMany();
      } else if (rawToken != null && !rawToken.isBlank()) {
         PasswordResetToken prt = this.resetTokens.findByTokenHash(sha256(rawToken)).orElse(null);
         if (prt != null && prt.isValid(Instant.now())) {
            Customer c = this.customers.findById(prt.getCustomerId()).orElse(null);
            if (c != null && !c.isAdmin()) {
               if (next != null && next.length() >= 8 && next.length() <= 128) {
                  prt.markUsed();
                  this.resetTokens.save(prt);
                  c.setPasswordHash(PasswordHasher.hash(next));
                  c.setEmailVerified(true);
                  c.revokeSessions();
                  c = this.customers.save(c);
                  this.alerts.notify(SecurityAlerts.Level.WARN, "pwreset:" + c.getId(), "Senha redefinida por link de recuperação", "IP", clientIp, "Conta", SecurityAlerts.maskEmail(c.getEmail()));
                  return this.session(c);
               } else {
                  throw ApiException.bad("A nova senha precisa ter de 8 a 128 caracteres.");
               }
            } else {
               throw invalidToken();
            }
         } else {
            throw invalidToken();
         }
      } else {
         throw invalidToken();
      }
   }

   private static ApiException invalidToken() {
      return ApiException.bad("Link inválido ou expirado. Peça um novo.");
   }

   private static String sha256(String s) {
      try {
         byte[] d = MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8));
         return Base64.getEncoder().encodeToString(d);
      } catch (NoSuchAlgorithmException e) {
         throw new IllegalStateException(e);
      }
   }

   private static String escapeHtml(String s) {
      return s == null ? "" : s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
   }

   private static String normalize(String email) {
      return email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
   }

   private static ApiException tooMany() {
      return new ApiException(HttpStatus.TOO_MANY_REQUESTS, "Muitas tentativas. Aguarde alguns minutos.");
   }

   public static record Session(String token, Long id, String name, String email) {
   }

   public static record Registered(boolean verificationRequired, String email) {
   }
}
