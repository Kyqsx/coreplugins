package br.com.coreplugins.server.admin;

import br.com.coreplugins.server.config.LicenseProperties;
import br.com.coreplugins.server.model.Customer;
import br.com.coreplugins.server.repo.CustomerRepository;
import br.com.coreplugins.server.service.ClientIp;
import br.com.coreplugins.server.web.ApiException;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping({"/api/admin/auth"})
public class AdminAuthController {
   private final AdminAuthService auth;
   private final CustomerRepository customers;
   private final LicenseProperties props;

   public AdminAuthController(AdminAuthService auth, CustomerRepository customers, LicenseProperties props) {
      this.auth = auth;
      this.customers = customers;
      this.props = props;
   }

   @PostMapping({"/login"})
   public AdminAuthService.AuthResult login(@RequestBody LoginReq r, HttpServletRequest req) {
      return this.auth.login(r.email(), r.password(), r.captchaToken(), ClientIp.safe(req, this.props.trustForwardedFor()));
   }

   @PostMapping({"/verify"})
   public AdminAuthService.AuthResult verify(@RequestBody VerifyReq r, HttpServletRequest req) {
      return this.auth.verify(r.challenge(), r.code(), ClientIp.safe(req, this.props.trustForwardedFor()));
   }

   @PostMapping({"/logout"})
   public Map logout(HttpServletRequest req) {
      Object id = req.getAttribute("coreplugins.adminId");
      if (id instanceof Long l) {
         this.auth.logout(l);
      }

      return Map.of("ok", true);
   }

   @GetMapping({"/me"})
   public Me me(HttpServletRequest req) {
      Object id = req.getAttribute("coreplugins.adminId");
      Customer var10000;
      if (id instanceof Long l) {
         var10000 = this.customers.findById(l).orElse(null);
      } else {
         var10000 = null;
      }

      Customer c = var10000;
      if (c == null) {
         throw new ApiException(HttpStatus.UNAUTHORIZED, "Sessão de administrador inválida ou expirada.");
      } else {
         return new Me(c.getId(), c.getName(), c.getEmail());
      }
   }

   public static record LoginReq(String email, String password, String captchaToken) {
   }

   public static record VerifyReq(String challenge, String code) {
   }

   public static record Me(Long id, String name, String email) {
   }
}
