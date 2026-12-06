package br.com.coreplugins.server.store.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * O limite global de upload é alto (jars de plugin, 128 MB), então o envio de bugs, aberto a qualquer cliente logado,
 * tem o próprio teto, checado pelo Content-Length ANTES do Spring ler o multipart (depois seria tarde: o corpo já teria
 * sido gravado em disco). Os limites finos por arquivo ficam no {@code BugReportService}.
 */
@Component
public class BugUploadLimitFilter extends OncePerRequestFilter {

    private static final long MAX_BODY = 20L * 1024 * 1024;

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        boolean bugs = request.getRequestURI().contains("/api/store/bugs") || request.getServletPath().contains("/api/store/bugs");
        return !(bugs && "POST".equalsIgnoreCase(request.getMethod()));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        long len = request.getContentLengthLong();
        if (len < 0 || len > MAX_BODY) {
            response.setStatus(len < 0 ? 411 : 413);
            response.setContentType("application/json;charset=UTF-8");
            String msg = len < 0 ? "Requisição sem tamanho definido." : "O envio passa de 20 MB. Reduza os anexos.";
            response.getOutputStream().write(("{\"error\":\"" + msg + "\"}").getBytes(StandardCharsets.UTF_8));
            return;
        }
        chain.doFilter(request, response);
    }
}
