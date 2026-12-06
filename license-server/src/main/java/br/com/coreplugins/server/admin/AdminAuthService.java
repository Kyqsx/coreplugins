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
import java.util.Locale;
import java.util.OptionalLong;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
public class AdminAuthService {
   private static final Logger log = LoggerFactory.getLogger(AdminAuthService.class);
   private static final String ISSUER = "CorePlugins";
   private final CustomerRepository customers;
   private final TokenService tokens;
   private final LoginRateLimiter limiter;
   private final LicenseProperties props;
   private final CaptchaService captcha;
   private final SecurityAlerts alerts;
   private static final int CAPTCHA_AFTER_FAILS = 2;
   private static final int CAPTCHA_AFTER_IP_FAILS = 3;

   public AdminAuthService(CustomerRepository customers, TokenService tokens, LoginRateLimiter limiter, LicenseProperties props, CaptchaService captcha, SecurityAlerts alerts) {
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
      String failIpKey = "adminloginfail-ip:" + clientIp;
      if (this.captchaNeeded(emailKey, failIpKey) && !this.captcha.verify(captchaToken, clientIp)) {
         throw captchaRequired();
      } else if (!this.limiter.allow("adminlogin:" + clientIp)) {
         this.alertBlocked(clientIp, e);
         throw tooMany();
      } else if (this.limiter.blocked(emailKey)) {
         this.alertBlocked(clientIp, e);
         throw tooMany();
      } else {
         Customer c = e.isEmpty() ? null : this.customers.findByEmailIgnoreCase(e).orElse(null);
         String stored = c == null ? PasswordHasher.dummy() : c.getPasswordHash();
         boolean passwordOk = PasswordHasher.verify(password == null ? "" : password, stored);
         if (passwordOk && c != null && c.isAdmin()) {
            this.limiter.reset(emailKey);
            if (!this.props.adminRequire2fa()) {
               return this.session(c, clientIp);
            } else {
               String challenge = this.tokens.issueChallenge(c.getId());
               if (c.isTotpEnabled()) {
                  return new AuthResult("totp", challenge, (String)null, (String)null, (String)null, (Long)null, (String)null, (String)null);
               } else {
                  if (c.getTotpSecret() == null) {
                     c.setTotpSecret(Totp.newSecret());
                     this.customers.save(c);
                  }

                  return new AuthResult("enroll", challenge, c.getTotpSecret(), Totp.uri("CorePlugins", c.getEmail(), c.getTotpSecret()), (String)null, (Long)null, (String)null, (String)null);
               }
            }
         } else {
            this.limiter.allow(emailKey);
            this.limiter.allow(failIpKey, 100);
            log.warn("Login de admin recusado: {} (ip {})", e, clientIp);
            int fails = this.limiter.count(emailKey);
            int ipFails = this.limiter.count(failIpKey);
            if (c != null && c.isAdmin()) {
               this.alerts.notify(SecurityAlerts.Level.WARN, "admin-badpw:" + clientIp, "Senha incorreta numa conta ADMIN", "IP", clientIp, "Conta", SecurityAlerts.maskEmail(e), "Falhas (conta/IP)", fails + " / " + ipFails);
            } else if (fails >= 3 || ipFails >= 5) {
               this.alerts.notify(SecurityAlerts.Level.WARN, "admin-fails:" + clientIp, "Várias falhas no login do painel", "IP", clientIp, "Conta", SecurityAlerts.maskEmail(e), "Falhas (conta/IP)", fails + " / " + ipFails);
            }

            throw new ApiException(HttpStatus.UNAUTHORIZED, "E-mail ou senha incorretos.", this.captchaNeeded(emailKey, failIpKey) ? "captcha_required" : null);
         }
      }
   }

   public AuthResult verify(String challenge, String code, String clientIp) {
      OptionalLong id = this.tokens.verifyChallenge(challenge);
      if (id.isEmpty()) {
         throw new ApiException(HttpStatus.UNAUTHORIZED, "O login expirou. Entre de novo com e-mail e senha.");
      } else {
         String userKey = "admin2fa:" + id.getAsLong();
         String ipKey = "admin2fa-ip:" + clientIp;
         if (!this.limiter.blocked(userKey) && !this.limiter.blocked(ipKey)) {
            Customer c = this.customers.findById(id.getAsLong()).orElse(null);
            if (c != null && c.isAdmin() && c.getTotpSecret() != null) {
               long step = Totp.verify(c.getTotpSecret(), code, System.currentTimeMillis(), c.getTotpLastStep());
               if (step < 0L) {
                  this.limiter.allow(userKey);
                  this.limiter.allow(ipKey);
                  log.warn("Código 2FA inválido para admin {} (ip {})", c.getEmail(), clientIp);
                  this.alerts.notify(SecurityAlerts.Level.CRITICAL, "admin2fa-bad:" + clientIp, 120000L, "2FA inválido no painel (a senha foi aceita!)", "IP", clientIp, "Conta", SecurityAlerts.maskEmail(c.getEmail()));
                  throw new ApiException(HttpStatus.UNAUTHORIZED, "Código inválido ou já usado. Espere o próximo código.");
               } else {
                  c.setTotpLastStep(step);
                  c.setTotpEnabled(true);
                  this.customers.save(c);
                  this.limiter.reset(userKey);
                  return this.session(c, clientIp);
               }
            } else {
               throw new ApiException(HttpStatus.UNAUTHORIZED, "O login expirou. Entre de novo com e-mail e senha.");
            }
         } else {
            this.alerts.notify(SecurityAlerts.Level.CRITICAL, "admin2fa-block:" + clientIp, "2FA do admin bloqueado por excesso de tentativas", "IP", clientIp, "Conta (id)", String.valueOf(id.getAsLong()));
            throw tooMany();
         }
      }
   }

   public void logout(long adminId) {
      this.customers.findById(adminId).ifPresent((c) -> {
         c.revokeSessions();
         this.customers.save(c);
         log.info("Admin {} saiu do painel; sessões revogadas", c.getEmail());
      });
   }

   private boolean captchaNeeded(String emailKey, String failIpKey) {
      return this.captcha.enabled() && (this.limiter.count(emailKey) >= 2 || this.limiter.count(failIpKey) >= 3);
   }

   private static ApiException captchaRequired() {
      return new ApiException(HttpStatus.PRECONDITION_REQUIRED, "Confirme que você não é um robô para continuar.", "captcha_required");
   }

   private void alertBlocked(String clientIp, String email) {
      this.alerts.notify(SecurityAlerts.Level.WARN, "admin-block:" + clientIp, "Login do painel bloqueado por excesso de tentativas", "IP", clientIp, "Conta", SecurityAlerts.maskEmail(email));
   }

   private AuthResult session(Customer c, String clientIp) {
      long exp = System.currentTimeMillis() + 3600000L;
      log.info("Admin {} entrou no painel", c.getEmail());
      this.alerts.notify(SecurityAlerts.Level.INFO, (String)null, "Admin entrou no painel", "IP", clientIp, "Conta", SecurityAlerts.maskEmail(c.getEmail()));
      return new AuthResult("done", (String)null, (String)null, (String)null, this.tokens.issueAdmin(c.getId(), c.getSessionVersion()), exp, c.getName(), c.getEmail());
   }

   private static ApiException tooMany() {
      return new ApiException(HttpStatus.TOO_MANY_REQUESTS, "Muitas tentativas. Aguarde alguns minutos.");
   }

   public static record AuthResult(String step, String challenge, String secret, String otpauthUri, String token, Long expiresAt, String name, String email) {
   }
}
