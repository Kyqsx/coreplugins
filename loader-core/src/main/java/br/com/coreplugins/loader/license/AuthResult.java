package br.com.coreplugins.loader.license;

import br.com.coreplugins.protocol.Protocol;
import java.util.Collections;
import java.util.List;

public final class AuthResult {
   private final String status;
   private final String address;
   private final List products;

   public AuthResult(String status, String address, List products) {
      this.status = status;
      this.address = address;
      this.products = Collections.unmodifiableList(products);
   }

   public String getStatus() {
      return this.status;
   }

   public String getAddress() {
      return this.address;
   }

   public List<Protocol.Grant> getProducts() {
      return this.products;
   }

   public boolean isOk() {
      return "ok".equals(this.status);
   }
}
