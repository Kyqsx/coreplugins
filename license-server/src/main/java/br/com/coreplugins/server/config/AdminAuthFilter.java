package br.com.coreplugins.server.config;

import br.com.coreplugins.server.model.Customer;
import br.com.coreplugins.server.repo.CustomerRepository;
import br.com.coreplugins.server.store.security.TokenCodec;
import br.com.coreplugins.server.store.security.TokenService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
public class AdminAuthFilter extends OncePerRequestFilter {
   public static final String ADMIN_ATTR = "coreplugins.adminId";
   private static final Set OPEN = Set.of("/api/admin/auth/login", "/api/admin/auth/verify");
   private static final Logger audit = LoggerFactory.getLogger("coreplugins.admin.audit");
   private final TokenService tokens;
   private final CustomerRepository customers;
   private final LicenseProperties props;

   public AdminAuthFilter(TokenService tokens, CustomerRepository customers, LicenseProperties props) {
      this.tokens = tokens;
      this.customers = customers;
      this.props = props;
   }

   protected boolean shouldNotFilter(HttpServletRequest request) {
      String raw = request.getRequestURI();
      String servletPath = request.getServletPath();
      if (OPEN.contains(raw) && OPEN.contains(servletPath)) {
         return true;
      } else {
         return !isAdminPath(request);
      }
   }

   static boolean isAdminPath(HttpServletRequest request) {
      return request.getRequestURI().contains("/api/admin") || request.getServletPath().contains("/api/admin");
   }

   protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain) throws ServletException, IOException {
      String header = request.getHeader("Authorization");
      Optional<TokenCodec.Claims> claims = Optional.empty();
      if (header != null && header.startsWith("Bearer ")) {
         claims = this.tokens.verifyAdmin(header.substring(7).trim());
      }

      Customer admin = claims.isPresent() ? this.customers.findById(claims.get().id()).orElse(null) : null;
      boolean ok = admin != null && admin.isAdmin() && admin.getSessionVersion() == ((TokenCodec.Claims)claims.get()).version() && (!this.props.adminRequire2fa() || admin.isTotpEnabled());
      if (!ok) {
         response.setStatus(401);
         response.setContentType("application/json;charset=UTF-8");
         response.getOutputStream().write("{\"error\":\"Faça login para continuar.\"}".getBytes(StandardCharsets.UTF_8));
      } else {
         String method = request.getMethod();
         if (!"GET".equals(method) && !"HEAD".equals(method) && !"OPTIONS".equals(method)) {
            audit.info("admin={} ({}) {} {}", new Object[]{admin.getId(), admin.getEmail(), method, request.getServletPath()});
         }

         request.setAttribute("coreplugins.adminId", admin.getId());
         chain.doFilter(request, response);
      }
   }
}
