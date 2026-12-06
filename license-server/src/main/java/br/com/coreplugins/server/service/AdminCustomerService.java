package br.com.coreplugins.server.service;

import br.com.coreplugins.server.model.AuthorizedServer;
import br.com.coreplugins.server.model.Customer;
import br.com.coreplugins.server.repo.AuthorizedServerRepository;
import br.com.coreplugins.server.repo.CustomerRepository;
import br.com.coreplugins.server.repo.EmailVerificationTokenRepository;
import br.com.coreplugins.server.repo.PasswordResetTokenRepository;
import br.com.coreplugins.server.repo.ServerProductRepository;
import br.com.coreplugins.server.store.model.BugReport;
import br.com.coreplugins.server.store.repo.BugAttachmentRepository;
import br.com.coreplugins.server.store.repo.BugReportRepository;
import br.com.coreplugins.server.store.repo.CheckinRepository;
import br.com.coreplugins.server.store.repo.EntitlementRepository;
import br.com.coreplugins.server.store.repo.PluginReviewRepository;
import br.com.coreplugins.server.store.security.SecurityAlerts;
import br.com.coreplugins.server.web.ApiException;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AdminCustomerService {
   private static final Pattern EMAIL = Pattern.compile("^[^@\\s]{1,64}@[^@\\s]{1,255}\\.[^@\\s]{2,}$");
   private final CustomerRepository customers;
   private final AuthorizedServerRepository servers;
   private final ServerProductRepository serverProducts;
   private final EntitlementRepository entitlements;
   private final PluginReviewRepository reviews;
   private final BugReportRepository bugs;
   private final BugAttachmentRepository bugAttachments;
   private final CheckinRepository checkins;
   private final PasswordResetTokenRepository resetTokens;
   private final EmailVerificationTokenRepository verifyTokens;
   private final SecurityAlerts alerts;

   public AdminCustomerService(CustomerRepository customers, AuthorizedServerRepository servers, ServerProductRepository serverProducts, EntitlementRepository entitlements, PluginReviewRepository reviews, BugReportRepository bugs, BugAttachmentRepository bugAttachments, CheckinRepository checkins, PasswordResetTokenRepository resetTokens, EmailVerificationTokenRepository verifyTokens, SecurityAlerts alerts) {
      this.customers = customers;
      this.servers = servers;
      this.serverProducts = serverProducts;
      this.entitlements = entitlements;
      this.reviews = reviews;
      this.bugs = bugs;
      this.bugAttachments = bugAttachments;
      this.checkins = checkins;
      this.resetTokens = resetTokens;
      this.verifyTokens = verifyTokens;
      this.alerts = alerts;
   }

   private Customer managed(Long id) {
      Customer c = (Customer)this.customers.findById(id).orElseThrow(() -> ApiException.notFound("Cliente não existe."));
      if (c.isAdmin()) {
         throw new ApiException(HttpStatus.FORBIDDEN, "Contas de administrador não são gerenciadas por aqui.");
      } else {
         return c;
      }
   }

   @Transactional
   public Customer update(Long id, String name, String email, Boolean emailVerified) {
      Customer c = this.managed(id);
      String n = name == null ? "" : name.trim();
      String e = email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
      if (n.length() >= 2 && n.length() <= 80) {
         if (!EMAIL.matcher(e).matches()) {
            throw ApiException.bad("E-mail inválido.");
         } else {
            this.customers.findByEmailIgnoreCase(e).ifPresent((other) -> {
               if (!other.getId().equals(id)) {
                  throw ApiException.bad("Já existe cliente com este e-mail.");
               }
            });
            boolean emailChanged = !e.equalsIgnoreCase(c.getEmail());
            c.setName(n);
            c.setEmail(e);
            if (emailChanged) {
               c.setEmailVerified(Boolean.TRUE.equals(emailVerified));
               c.revokeSessions();
               this.resetTokens.deleteByCustomerId(id);
               this.verifyTokens.deleteByCustomerId(id);
            } else if (emailVerified != null) {
               c.setEmailVerified(emailVerified);
            }

            return (Customer)this.customers.save(c);
         }
      } else {
         throw ApiException.bad("Informe o nome (2 a 80 caracteres).");
      }
   }

   @Transactional
   public void revokeSessions(Long id) {
      Customer c = this.managed(id);
      c.revokeSessions();
      this.customers.save(c);
   }

   @Transactional
   public void delete(Long id) {
      Customer c = this.managed(id);
      List<AuthorizedServer> mine = this.servers.findByCustomerId(id);

      for(AuthorizedServer s : mine) {
         this.serverProducts.deleteByServerId(s.getId());
      }

      this.serverProducts.flush();
      this.servers.deleteAll(mine);
      this.entitlements.deleteByCustomerId(id);
      this.reviews.deleteByCustomerId(id);
      List<BugReport> myBugs = this.bugs.findByCustomerId(id);
      myBugs.forEach((b) -> this.bugAttachments.deleteByReportId(b.getId()));
      this.bugs.deleteAll(myBugs);
      this.checkins.deleteByCustomerId(id);
      this.resetTokens.deleteByCustomerId(id);
      this.verifyTokens.deleteByCustomerId(id);
      this.customers.delete(c);
      this.alerts.notify(SecurityAlerts.Level.WARN, "cust-del:" + id, "Cliente excluído pelo painel admin", "Conta", SecurityAlerts.maskEmail(c.getEmail()), "Saldo perdido (centavos)", String.valueOf(c.getBalanceCents()));
   }
}
