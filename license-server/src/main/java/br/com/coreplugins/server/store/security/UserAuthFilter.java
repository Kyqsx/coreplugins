package br.com.coreplugins.server.store.security;

import br.com.coreplugins.server.repo.CustomerRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
public class UserAuthFilter extends OncePerRequestFilter {
   public static final String USER_ATTR = "coreplugins.userId";
   private final TokenService tokens;
   private final CustomerRepository customers;
   private static final Pattern PUBLIC_IMAGE = Pattern.compile("^/api/store/products/[A-Za-z0-9._-]{1,64}/images/[0-9]{1,18}$");
   private static final Pattern PUBLIC_REVIEWS = Pattern.compile("^/api/store/products/[A-Za-z0-9._-]{1,64}/reviews$");

   public UserAuthFilter(TokenService tokens, CustomerRepository customers) {
      this.tokens = tokens;
      this.customers = customers;
   }

   protected boolean shouldNotFilter(HttpServletRequest request) {
      String raw = request.getRequestURI();
      String servletPath = request.getServletPath();
      if (!raw.contains("/api/store") && !servletPath.contains("/api/store")) {
         return true;
      } else {
         return isPublic(raw) && isPublic(servletPath);
      }
   }

   private static boolean isPublic(String uri) {
      return uri.equals("/api/store/catalog") || uri.equals("/api/store/announcements") || uri.equals("/api/store/theme") || PUBLIC_IMAGE.matcher(uri).matches() || PUBLIC_REVIEWS.matcher(uri).matches() || uri.startsWith("/api/store/auth/") || uri.equals("/api/store/mercadopago/webhook");
   }

   protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain) throws ServletException, IOException {
      String header = request.getHeader("Authorization");
      OptionalLong id = OptionalLong.empty();
      if (header != null && header.startsWith("Bearer ")) {
         Optional<TokenCodec.Claims> claims = this.tokens.verify(header.substring(7).trim());
         if (claims.isPresent()) {
            Optional<Integer> current = this.customers.findSessionVersion(((TokenCodec.Claims)claims.get()).id());
            if (current.isPresent() && (Integer)current.get() == ((TokenCodec.Claims)claims.get()).version()) {
               id = OptionalLong.of(((TokenCodec.Claims)claims.get()).id());
            }
         }
      }

      if (id.isEmpty()) {
         response.setStatus(401);
         response.setContentType("application/json;charset=UTF-8");
         response.getOutputStream().write("{\"error\":\"Faça login para continuar.\"}".getBytes(StandardCharsets.UTF_8));
      } else {
         request.setAttribute("coreplugins.userId", id.getAsLong());
         chain.doFilter(request, response);
      }
   }
}
