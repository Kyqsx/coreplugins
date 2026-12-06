package br.com.coreplugins.server.web;

import br.com.coreplugins.server.model.Customer;
import br.com.coreplugins.server.service.AdminCustomerService;
import java.util.Map;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping({"/api/admin"})
public class AdminCustomerController {
   private final AdminCustomerService service;

   public AdminCustomerController(AdminCustomerService service) {
      this.service = service;
   }

   @PutMapping({"/customers/{id}"})
   public Customer update(@PathVariable Long id, @RequestBody UpdateReq r) {
      return this.service.update(id, r.name(), r.email(), r.emailVerified());
   }

   @PostMapping({"/customers/{id}/revoke-sessions"})
   public Map revokeSessions(@PathVariable Long id) {
      this.service.revokeSessions(id);
      return Map.of("ok", true);
   }

   @DeleteMapping({"/customers/{id}"})
   public Map delete(@PathVariable Long id) {
      this.service.delete(id);
      return Map.of("ok", true);
   }

   public static record UpdateReq(String name, String email, Boolean emailVerified) {
   }
}
