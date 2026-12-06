package br.com.coreplugins.server.config;

import br.com.coreplugins.server.service.ClientIp;
import br.com.coreplugins.server.store.security.SecurityAlerts;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
@Order(-2147483628)
public class AdminIpFilter extends OncePerRequestFilter {
   private final IpAllowlist allowed;
   private final LicenseProperties props;
   private final SecurityAlerts alerts;
   private final ObjectMapper json = new ObjectMapper();

   public AdminIpFilter(LicenseProperties props, SecurityAlerts alerts) {
      this.props = props;
      this.alerts = alerts;
      this.allowed = new IpAllowlist(props.adminAllowedIps());
   }

   protected boolean shouldNotFilter(HttpServletRequest request) {
      return this.allowed.isEmpty() || !AdminAuthFilter.isAdminPath(request);
   }

   protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain) throws ServletException, IOException {
      String ip = ClientIp.safe(request, this.props.trustForwardedFor());
      if (this.allowed.matches(ip)) {
         chain.doFilter(request, response);
      } else {
         this.alerts.notify(SecurityAlerts.Level.WARN, "admin-ip:" + ip, 1800000L, "Acesso a /api/admin de IP fora da lista", "IP", ip, "Método", request.getMethod());
         Map<String, Object> body = new LinkedHashMap();
         body.put("timestamp", Instant.now().toString());
         body.put("status", 404);
         body.put("error", "Not Found");
         body.put("path", request.getRequestURI());
         response.setStatus(404);
         response.setContentType("application/json");
         response.getOutputStream().write(this.json.writeValueAsString(body).getBytes(StandardCharsets.UTF_8));
      }
   }
}
