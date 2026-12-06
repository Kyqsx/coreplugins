package br.com.coreplugins.server.store.web;

import br.com.coreplugins.server.model.Customer;
import br.com.coreplugins.server.store.service.AuthService;
import br.com.coreplugins.server.store.service.OrderService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping({"/api/store"})
@ConditionalOnProperty(
   prefix = "store",
   name = {"payment-mode"},
   havingValue = "simulated",
   matchIfMissing = true
)
public class SimulatedPaymentController {
   private final OrderService orders;
   private final AuthService auth;

   public SimulatedPaymentController(OrderService orders, AuthService auth) {
      this.orders = orders;
      this.auth = auth;
   }

   @PostMapping({"/orders/{id}/simulate-pay"})
   public OrderService.OrderView simulatePay(@PathVariable Long id, HttpServletRequest req) {
      Customer customer = this.auth.require((Long)req.getAttribute("coreplugins.userId"));
      return this.orders.simulatePay(customer.getId(), id);
   }
}
