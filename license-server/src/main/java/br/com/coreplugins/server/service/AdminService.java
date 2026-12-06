package br.com.coreplugins.server.service;

import br.com.coreplugins.server.model.AuthorizedServer;
import br.com.coreplugins.server.model.Customer;
import br.com.coreplugins.server.model.ServerProduct;
import br.com.coreplugins.server.repo.AuthorizedServerRepository;
import br.com.coreplugins.server.repo.CustomerRepository;
import br.com.coreplugins.server.repo.ProductRepository;
import br.com.coreplugins.server.repo.ProductVersionRepository;
import br.com.coreplugins.server.repo.ServerProductRepository;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AdminService {
   private final CustomerRepository customers;
   private final AuthorizedServerRepository servers;
   private final ServerProductRepository serverProducts;
   private final ProductRepository products;
   private final ProductVersionRepository versions;

   public AdminService(CustomerRepository customers, AuthorizedServerRepository servers, ServerProductRepository serverProducts, ProductRepository products, ProductVersionRepository versions) {
      this.customers = customers;
      this.servers = servers;
      this.serverProducts = serverProducts;
      this.products = products;
      this.versions = versions;
   }

   @Transactional
   public Customer createCustomer(String name, String email) {
      String e = email.trim().toLowerCase(Locale.ROOT);
      if (this.customers.findByEmailIgnoreCase(e).isPresent()) {
         throw new IllegalArgumentException("Já existe cliente com este e-mail");
      } else {
         return (Customer)this.customers.save(new Customer(name.trim(), e));
      }
   }

   @Transactional
   public ServerView createServer(Long customerId, String ip, int port, String label, List<ProductGrantReq> grants) {
      this.customers.findById(customerId).orElseThrow(() -> new IllegalArgumentException("Cliente não existe"));
      String normalized = ClientIp.normalize(ip);
      if (this.servers.findByIpAndPort(normalized, port).isPresent()) {
         throw new IllegalArgumentException("IP:porta já cadastrado");
      } else {
         AuthorizedServer s = this.servers.save(new AuthorizedServer(customerId, normalized, port, label));
         this.replaceProducts(s.getId(), grants);
         return this.view(s);
      }
   }

   @Transactional
   public ServerView updateAddress(Long id, String ip, int port, String label) {
      AuthorizedServer s = this.get(id);
      String normalized = ClientIp.normalize(ip);
      this.servers.findByIpAndPort(normalized, port).ifPresent((other) -> {
         if (!other.getId().equals(id)) {
            throw new IllegalArgumentException("IP:porta já cadastrado em outro servidor");
         }
      });
      s.setIp(normalized);
      s.setPort(port);
      s.setLabel(label != null && !label.trim().isEmpty() ? label.trim().substring(0, Math.min(label.trim().length(), 60)) : null);
      return this.view(s);
   }

   @Transactional
   public ServerView setProducts(Long id, List<ProductGrantReq> grants) {
      AuthorizedServer s = this.get(id);
      this.replaceProducts(id, grants);
      return this.view(s);
   }

   @Transactional
   public ServerView setActive(Long id, boolean active) {
      AuthorizedServer s = this.get(id);
      s.setActive(active);
      return this.view(s);
   }

   @Transactional
   public void deleteServer(Long id) {
      AuthorizedServer s = this.get(id);
      this.serverProducts.deleteByServerId(id);
      this.serverProducts.flush();
      this.servers.delete(s);
   }

   @Transactional(
      readOnly = true
   )
   public List<ServerView> listServers(Long customerId) {
      List<AuthorizedServer> all = customerId == null ? this.servers.findAll() : this.servers.findByCustomerId(customerId);
      List<ServerView> out = new ArrayList<>();

      for(AuthorizedServer s : all) {
         out.add(this.view(s));
      }

      return out;
   }

   private void replaceProducts(Long serverId, List<ProductGrantReq> grants) {
      Set<String> seen = new HashSet<>();
      List<ServerProduct> toSave = new ArrayList<>();

      for(ProductGrantReq g : grants == null ? List.<ProductGrantReq>of() : grants) {
         if (!this.products.existsById(g.productId())) {
            throw new IllegalArgumentException("Produto '" + g.productId() + "' não existe");
         }

         String v = g.version() != null && !g.version().isBlank() ? g.version().trim() : null;
         if (v != null && this.versions.findByProductIdAndVersion(g.productId(), v).isEmpty()) {
            throw new IllegalArgumentException("Versão '" + v + "' do produto '" + g.productId() + "' não existe");
         }

         if (seen.add(g.productId())) {
            toSave.add(new ServerProduct(serverId, g.productId(), g.expiresAt(), v));
         }
      }

      this.serverProducts.deleteByServerId(serverId);
      this.serverProducts.flush();
      this.serverProducts.saveAll(toSave);
   }

   private AuthorizedServer get(Long id) {
      return (AuthorizedServer)this.servers.findById(id).orElseThrow(() -> new IllegalArgumentException("Servidor não existe"));
   }

   private ServerView view(AuthorizedServer s) {
      List<ProductGrantReq> list = new ArrayList<>();

      for(ServerProduct sp : this.serverProducts.findByServerId(s.getId())) {
         list.add(new ProductGrantReq(sp.getProductId(), sp.getExpiresAt(), sp.getVersion()));
      }

      return new ServerView(s.getId(), s.getCustomerId(), s.getIp(), s.getPort(), s.getLabel(), s.isActive(), s.getLastSeenAt(), list);
   }

   public static record ProductGrantReq(String productId, Instant expiresAt, String version) {
   }

   public static record ServerView(Long id, Long customerId, String ip, int port, String label, boolean active, Instant lastSeenAt, List<ProductGrantReq> products) {
   }
}
