package br.com.coreplugins.server.service;

import br.com.coreplugins.protocol.Protocol;
import br.com.coreplugins.server.crypto.SigningService;
import br.com.coreplugins.server.model.AuthorizedServer;
import br.com.coreplugins.server.model.Product;
import br.com.coreplugins.server.model.ProductVersion;
import br.com.coreplugins.server.model.ServerProduct;
import br.com.coreplugins.server.repo.AuthorizedServerRepository;
import br.com.coreplugins.server.repo.ProductRepository;
import br.com.coreplugins.server.repo.ProductVersionRepository;
import br.com.coreplugins.server.repo.ServerProductRepository;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class LicenseService {
   private final AuthorizedServerRepository servers;
   private final ServerProductRepository serverProducts;
   private final ProductRepository products;
   private final ProductVersionRepository versions;
   private final SigningService signing;
   private static final Set PLATFORMS = Set.of("bukkit", "bungee", "velocity");

   public LicenseService(AuthorizedServerRepository servers, ServerProductRepository serverProducts, ProductRepository products, ProductVersionRepository versions, SigningService signing) {
      this.servers = servers;
      this.serverProducts = serverProducts;
      this.products = products;
      this.versions = versions;
      this.signing = signing;
   }

   @Transactional
   public AuthResponse authenticate(String ip, int port, String nonce) {
      return this.authenticate(ip, port, nonce, "bukkit");
   }

   @Transactional
   public AuthResponse authenticate(String ip, int port, String nonce, String platform) {
      String wanted = platform == null ? "bukkit" : platform.trim().toLowerCase(Locale.ROOT);
      if (!PLATFORMS.contains(wanted)) {
         wanted = "bukkit";
      }

      String forPlatform = wanted;
      String address = Protocol.address(ip, port);
      Optional<AuthorizedServer> found = this.servers.findByIpAndPort(ip, port);
      if (found.isEmpty()) {
         return this.signed("not_found", address, nonce, List.of());
      } else {
         AuthorizedServer server = (AuthorizedServer)found.get();
         if (!server.isActive()) {
            return this.signed("revoked", address, nonce, List.of());
         } else {
            server.setLastSeenAt(Instant.now());
            List<GrantDto> grants = new ArrayList<>();
            Instant now = Instant.now();

            for(ServerProduct sp : this.serverProducts.findByServerId(server.getId())) {
               if (sp.getExpiresAt() == null || !sp.getExpiresAt().isBefore(now)) {
                  Product p = this.products.findById(sp.getProductId()).orElse(null);
                  if (p != null && p.isActive() && p.getLatestVersion() != null) {
                     Optional<ProductVersion> chosen = sp.getVersion() == null ? Optional.empty() : this.versions.findByProductIdAndVersion(p.getId(), sp.getVersion());
                     if (chosen.isEmpty()) {
                        chosen = this.versions.findByProductIdAndVersion(p.getId(), p.getLatestVersion());
                     }

                     chosen.filter((v) -> v.supportsPlatform(forPlatform)).ifPresent((v) -> grants.add(new GrantDto(p.getId(), v.getVersion(), v.getSha256())));
                  }
               }
            }

            return this.signed("ok", address, nonce, grants);
         }
      }
   }

   @Transactional(
      readOnly = true
   )
   public Optional<ProductVersion> authorizeDownload(String ip, int port, String productId, String version) {
      AuthorizedServer server = this.servers.findByIpAndPort(ip, port).orElse(null);
      if (server != null && server.isActive()) {
         Instant now = Instant.now();
         boolean licensed = this.serverProducts.findByServerId(server.getId()).stream().anyMatch((sp) -> sp.getProductId().equals(productId) && (sp.getExpiresAt() == null || sp.getExpiresAt().isAfter(now)));
         if (!licensed) {
            return Optional.empty();
         } else {
            Product p = this.products.findById(productId).orElse(null);
            if (p != null && p.isActive()) {
               String wanted = version != null && !version.isBlank() ? version : p.getLatestVersion();
               return wanted == null ? Optional.empty() : this.versions.findByProductIdAndVersion(productId, wanted);
            } else {
               return Optional.empty();
            }
         }
      } else {
         return Optional.empty();
      }
   }

   private AuthResponse signed(String status, String address, String nonce, List<GrantDto> grants) {
      long issuedAt = System.currentTimeMillis();
      List<Protocol.Grant> pg = new ArrayList<>();

      for(GrantDto g : grants) {
         pg.add(new Protocol.Grant(g.id(), g.version(), g.sha256()));
      }

      String signature = this.signing.sign(Protocol.canonical(status, address, issuedAt, nonce, pg));
      return new AuthResponse(status, address, issuedAt, nonce, grants, signature);
   }

   public static record AuthResponse(String status, String address, long issuedAt, String nonce, List<GrantDto> products, String signature) {
   }

   public static record GrantDto(String id, String version, String sha256) {
   }
}
