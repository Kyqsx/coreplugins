package br.com.coreplugins.server.admin;

import br.com.coreplugins.server.crypto.SigningService;
import br.com.coreplugins.server.web.ApiException;
import java.security.GeneralSecurityException;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping({"/api/admin/keys"})
public class AdminKeysController {
   private final SigningService signing;

   public AdminKeysController(SigningService signing) {
      this.signing = signing;
   }

   @GetMapping
   public Map keys() {
      return Map.of("publicKeys", this.signing.publicKeysBase64());
   }

   @PostMapping({"/rotate"})
   public Map rotate(@RequestBody RotateReq r) throws GeneralSecurityException {
      if (r != null && "ROTATE".equals(r.confirm())) {
         this.signing.rotate();
         return Map.of("publicKeys", this.signing.publicKeysBase64());
      } else {
         throw new ApiException(HttpStatus.BAD_REQUEST, "Envie {\"confirm\":\"ROTATE\"} para confirmar a rotação.");
      }
   }

   public static record RotateReq(String confirm) {
   }
}
