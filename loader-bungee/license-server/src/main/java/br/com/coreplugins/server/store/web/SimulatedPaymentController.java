package br.com.coreplugins.server.store.web;

import br.com.coreplugins.server.model.Customer;
import br.com.coreplugins.server.store.security.UserAuthFilter;
import br.com.coreplugins.server.store.service.AuthService;
import br.com.coreplugins.server.store.service.OrderService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Pagamento simulado: só para desenvolvimento/testes locais (store.payment-mode=simulated, ver application.yml).
 *
 * <p>Com @ConditionalOnProperty, esta controller inteira — e portanto a rota /orders/{id}/simulate-pay — só é
 * registrada quando o perfil é mesmo o simulado. No jar de produção (payment-mode=mercadopago), o Spring não cria
 * este bean e a rota deixa de existir: uma chamada direta devolve 404, não um 403 condicional em tempo de
 * execução. {@link OrderService#simulatePay} mantém sua própria checagem como segunda camada de defesa.
 *
 * <p>Terceira camada, no boot: no perfil {@code prod}, o bean {@code PaymentGateway} (ver {@code StoreConfig} em
 * br.com.coreplugins.server.store) recusa subir o servidor inteiro se {@code payment-mode} não for "mercadopago"
 * ({@code store.require-live-gateway=true}, ver application-prod.yml). Isto fecha o cenário do achado M-01 do
 * pentest ("a flag fica ligada em teste e é esquecida"): mesmo que alguém suba produção sem definir PAYMENT_MODE,
 * o deploy falha em vez de servir pedidos de graça.
 */
@RestController
@RequestMapping("/api/store")
@ConditionalOnProperty(prefix = "store", name = "payment-mode", havingValue = "simulated", matchIfMissing = true)
public class SimulatedPaymentController {

    private final OrderService orders;
    private final AuthService auth;

    public SimulatedPaymentController(OrderService orders, AuthService auth) {
        this.orders = orders;
        this.auth = auth;
    }

    @PostMapping("/orders/{id}/simulate-pay")
    public OrderService.OrderView simulatePay(@PathVariable Long id, HttpServletRequest req) {
        Customer customer = auth.require((Long) req.getAttribute(UserAuthFilter.USER_ATTR));
        return orders.simulatePay(customer.getId(), id);
    }
}
