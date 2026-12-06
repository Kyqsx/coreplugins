package br.com.coreplugins.server.store.service;

import br.com.coreplugins.server.model.AuthorizedServer;
import br.com.coreplugins.server.repo.AuthorizedServerRepository;
import br.com.coreplugins.server.service.AdminService;
import br.com.coreplugins.server.store.StoreProperties;
import br.com.coreplugins.server.store.model.Entitlement;
import br.com.coreplugins.server.store.repo.EntitlementRepository;
import br.com.coreplugins.server.web.ApiException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Service;

@Service
public class StoreServerService {
   private final AdminService admin;
   private final AuthorizedServerRepository servers;
   private final EntitlementRepository entitlements;
   private final StoreProperties props;

   public StoreServerService(AdminService admin, AuthorizedServerRepository servers, EntitlementRepository entitlements, StoreProperties props) {
      this.admin = admin;
      this.servers = servers;
      this.entitlements = entitlements;
      this.props = props;
   }

   public List list(Long customerId) {
      return this.admin.listServers(customerId);
   }

   public AdminService.ServerView create(Long customerId, String ip, Integer port, String label) {
      if (this.servers.findByCustomerId(customerId).size() >= this.props.maxServersPerCustomer()) {
         throw ApiException.bad("Limite de " + this.props.maxServersPerCustomer() + " servidores por conta.");
      } else {
         return this.admin.createServer(customerId, requireIp(ip), requirePort(port), cleanLabel(label), List.of());
      }
   }

   public AdminService.ServerView changeAddress(Long customerId, Long serverId, String ip, Integer port, String label) {
      this.owned(customerId, serverId);
      return this.admin.updateAddress(serverId, requireIp(ip), requirePort(port), cleanLabel(label));
   }

   public void delete(Long customerId, Long serverId) {
      this.owned(customerId, serverId);
      this.admin.deleteServer(serverId);
   }

   public AdminService.ServerView setProducts(Long customerId, Long serverId, List<Selection> selections) {
      this.owned(customerId, serverId);
      Set<String> mine = new HashSet<>();

      for(Entitlement e : this.entitlements.findByCustomerId(customerId)) {
         mine.add(e.getProductId());
      }

      List<AdminService.ProductGrantReq> grants = new ArrayList<>();

      for(Selection sel : selections == null ? List.<Selection>of() : selections) {
         if (sel == null || sel.productId() == null || !mine.contains(sel.productId())) {
            String var10000 = sel == null ? "" : sel.productId();
            throw ApiException.bad("Você não possui o plugin '" + var10000 + "'.");
         }

         grants.add(new AdminService.ProductGrantReq(sel.productId(), (Instant)null, sel.version()));
      }

      return this.admin.setProducts(serverId, grants);
   }

   private AuthorizedServer owned(Long customerId, Long serverId) {
      AuthorizedServer s = (AuthorizedServer)this.servers.findById(serverId).orElseThrow(() -> ApiException.notFound("Servidor não encontrado."));
      if (!s.getCustomerId().equals(customerId)) {
         throw ApiException.notFound("Servidor não encontrado.");
      } else {
         return s;
      }
   }

   private static String requireIp(String ip) {
      if (ip != null && !ip.isBlank() && ip.length() <= 64) {
         return ip.trim();
      } else {
         throw ApiException.bad("Informe o IP do servidor.");
      }
   }

   private static int requirePort(Integer port) {
      if (port != null && port >= 1 && port <= 65535) {
         return port;
      } else {
         throw ApiException.bad("Porta inválida (1 a 65535).");
      }
   }

   private static String cleanLabel(String label) {
      if (label == null) {
         return null;
      } else {
         String l = label.trim();
         return l.isEmpty() ? null : l.substring(0, Math.min(l.length(), 60));
      }
   }

   public static record Selection(String productId, String version) {
   }
}
