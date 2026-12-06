package br.com.coreplugins.server.admin;

import br.com.coreplugins.server.config.LicenseProperties;
import br.com.coreplugins.server.model.Customer;
import br.com.coreplugins.server.repo.CustomerRepository;
import br.com.coreplugins.server.store.security.PasswordHasher;
import java.util.Locale;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

@Component
public class AdminBootstrap implements ApplicationRunner {
   private static final Logger log = LoggerFactory.getLogger(AdminBootstrap.class);
   private static final int MIN_PASSWORD = 12;
   private final CustomerRepository customers;
   private final LicenseProperties props;

   public AdminBootstrap(CustomerRepository customers, LicenseProperties props) {
      this.customers = customers;
      this.props = props;
   }

   public void run(ApplicationArguments args) {
      if (!this.props.adminRequire2fa()) {
         log.warn("ADMIN_REQUIRE_2FA=false: o painel admin entra só com e-mail e senha. Use apenas em teste local.");
      }

      String email = this.props.adminEmail() == null ? "" : this.props.adminEmail().trim().toLowerCase(Locale.ROOT);
      if (email.isEmpty()) {
         boolean any = this.customers.findAll().stream().anyMatch(Customer::isAdmin);
         if (!any) {
            log.warn("Nenhum administrador cadastrado: defina ADMIN_EMAIL e ADMIN_PASSWORD para criar o primeiro.");
         }

      } else {
         Customer c = this.customers.findByEmailIgnoreCase(email).orElse(null);
         String password = this.props.adminPassword();
         if (c == null) {
            requireStrong(password);
            c = new Customer("Administrador", email);
            c.setPasswordHash(PasswordHasher.hash(password));
            c.setRole("ADMIN");
            this.customers.save(c);
            log.info("Administrador {} criado. Entre no painel para cadastrar o app de autenticação (2FA).", email);
         } else {
            boolean changed = false;
            if (!c.isAdmin()) {
               c.setRole("ADMIN");
               changed = true;
               log.info("Conta {} promovida a administrador.", email);
            }

            if (c.getPasswordHash() == null || this.props.adminReset()) {
               requireStrong(password);
               c.setPasswordHash(PasswordHasher.hash(password));
               c.revokeSessions();
               changed = true;
            }

            if (this.props.adminReset()) {
               c.setTotpSecret((String)null);
               c.setTotpEnabled(false);
               c.setTotpLastStep((Long)null);
               changed = true;
               log.warn("ADMIN_RESET: senha e 2FA de {} foram zerados. Remova ADMIN_RESET e ADMIN_PASSWORD do ambiente.", email);
            }

            if (changed) {
               this.customers.save(c);
            }

         }
      }
   }

   private static void requireStrong(String password) {
      if (password == null || password.length() < 12) {
         throw new IllegalStateException("ADMIN_PASSWORD precisa ter ao menos 12 caracteres.");
      }
   }
}
