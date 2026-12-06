package br.com.coreplugins.server.store.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
public class BugUploadLimitFilter extends OncePerRequestFilter {
   private static final long MAX_BODY = 20971520L;

   protected boolean shouldNotFilter(HttpServletRequest request) {
      boolean bugs = request.getRequestURI().contains("/api/store/bugs") || request.getServletPath().contains("/api/store/bugs");
      return !bugs || !"POST".equalsIgnoreCase(request.getMethod());
   }

   protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain) throws ServletException, IOException {
      long len = request.getContentLengthLong();
      if (len >= 0L && len <= 20971520L) {
         chain.doFilter(request, response);
      } else {
         response.setStatus(len < 0L ? 411 : 413);
         response.setContentType("application/json;charset=UTF-8");
         String msg = len < 0L ? "Requisição sem tamanho definido." : "O envio passa de 20 MB. Reduza os anexos.";
         response.getOutputStream().write(("{\"error\":\"" + msg + "\"}").getBytes(StandardCharsets.UTF_8));
      }
   }
}
