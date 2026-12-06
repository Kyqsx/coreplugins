package br.com.coreplugins.server.config;

import br.com.coreplugins.server.service.ClientIp;
import br.com.coreplugins.server.store.security.SecurityAlerts;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Segunda camada (a primeira é o Caddy) para o achado M-02: /api/admin/** só responde para os IPs de
 * {@code license.admin-allowed-ips}. Qualquer outro IP recebe 404 no mesmo formato de uma rota que não existe, sem
 * passar nem pelo login: a rota admin nem confirma que está ali. Lista vazia = filtro desligado (comportamento antigo).
 *
 * <p>Roda ANTES do {@link AdminAuthFilter} e usa o mesmo critério fail-closed de caminho (URI bruta OU servletPath
 * normalizado), então {@code /api/admin;x=1/...} e variantes também caem aqui. O IP vem de {@link ClientIp}, igual
 * ao resto do servidor: com {@code TRUST_FORWARDED_FOR=true} só confie nisso se a porta do Spring não for acessível
 * direto (senão qualquer um forja o X-Forwarded-For).
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 20)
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

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return allowed.isEmpty() || !AdminAuthFilter.isAdminPath(request);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String ip = ClientIp.safe(request, props.trustForwardedFor());
        if (allowed.matches(ip)) {
            chain.doFilter(request, response);
            return;
        }
        alerts.notify(SecurityAlerts.Level.WARN, "admin-ip:" + ip, 30L * 60 * 1000,
                "Acesso a /api/admin de IP fora da lista", "IP", ip, "Método", request.getMethod());
        // Mesmo formato do 404 padrão do Spring Boot, para não diferenciar "rota admin bloqueada" de "rota inexistente".
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("timestamp", Instant.now().toString());
        body.put("status", 404);
        body.put("error", "Not Found");
        body.put("path", request.getRequestURI());
        response.setStatus(404);
        response.setContentType("application/json");
        response.getOutputStream().write(json.writeValueAsString(body).getBytes(StandardCharsets.UTF_8));
    }
}
