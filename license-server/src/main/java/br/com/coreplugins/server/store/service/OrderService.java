package br.com.coreplugins.server.store.service;

import br.com.coreplugins.server.model.Customer;
import br.com.coreplugins.server.model.Product;
import br.com.coreplugins.server.repo.ProductRepository;
import br.com.coreplugins.server.store.StoreProperties;
import br.com.coreplugins.server.store.model.Coupon;
import br.com.coreplugins.server.store.model.OrderItem;
import br.com.coreplugins.server.store.model.StoreOrder;
import br.com.coreplugins.server.store.payment.PaymentGateway;
import br.com.coreplugins.server.store.payment.PaymentState;
import br.com.coreplugins.server.store.payment.PixCharge;
import br.com.coreplugins.server.store.repo.EntitlementRepository;
import br.com.coreplugins.server.store.repo.OrderItemRepository;
import br.com.coreplugins.server.store.repo.StoreOrderRepository;
import br.com.coreplugins.server.web.ApiException;
import java.io.IOException;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
public class OrderService {
   private static final Logger log = LoggerFactory.getLogger(OrderService.class);
   public static final int MIN_DEPOSIT_CENTS = 500;
   public static final int MAX_DEPOSIT_CENTS = 200000;
   private final StoreOrderRepository orders;
   private final OrderItemRepository items;
   private final ProductRepository products;
   private final EntitlementRepository entitlements;
   private final FulfillmentService fulfillment;
   private final PaymentGateway gateway;
   private final StoreProperties props;
   private final CouponService coupons;
   private final WalletService wallet;

   public OrderService(StoreOrderRepository orders, OrderItemRepository items, ProductRepository products, EntitlementRepository entitlements, FulfillmentService fulfillment, PaymentGateway gateway, StoreProperties props, CouponService coupons, WalletService wallet) {
      this.orders = orders;
      this.items = items;
      this.products = products;
      this.entitlements = entitlements;
      this.fulfillment = fulfillment;
      this.gateway = gateway;
      this.props = props;
      this.coupons = coupons;
      this.wallet = wallet;
   }

   private Cart priceCart(Customer customer, List<String> productIds) {
      if (productIds != null && !productIds.isEmpty()) {
         Set<String> unique = new LinkedHashSet<>(productIds);
         if (unique.size() > 20) {
            throw ApiException.bad("Pedido grande demais.");
         } else {
            List<Product> chosen = new ArrayList<>();
            int total = 0;

            for(String id : unique) {
               Product p = (Product)this.products.findById(id).orElseThrow(() -> ApiException.bad("Plugin '" + id + "' não existe."));
               if (!p.isActive() || p.getPriceCents() <= 0 || p.getLatestVersion() == null) {
                  throw ApiException.bad("O plugin " + p.getName() + " não está à venda.");
               }

               if (this.entitlements.existsByCustomerIdAndProductId(customer.getId(), id)) {
                  throw ApiException.bad("Você já possui o plugin " + p.getName() + ".");
               }

               chosen.add(p);
               total += p.getPriceCents();
            }

            return new Cart(chosen, total);
         }
      } else {
         throw ApiException.bad("Escolha ao menos um plugin.");
      }
   }

   private static boolean has(String code) {
      return code != null && !code.isBlank();
   }

   public Quote quote(Customer customer, List<String> productIds, String couponCode) {
      this.releaseExpired(customer.getId());
      Cart cart = this.priceCart(customer, productIds);
      int discount = 0;
      String code = null;
      if (has(couponCode)) {
         Coupon c = this.coupons.validateDiscount(customer.getId(), couponCode, cart.subtotalCents());
         discount = c.compute(cart.subtotalCents());
         code = c.getCode();
      }

      int total = cart.subtotalCents() - discount;
      long balance = this.wallet.balance(customer.getId());
      int used = (int)Math.min(balance, (long)total);
      return new Quote(cart.subtotalCents(), discount, total, code, balance, used, total - used);
   }

   public OrderView checkout(Customer customer, List<String> productIds, String couponCode, boolean useBalance) {
      this.releaseExpired(customer.getId());
      Cart cart = this.priceCart(customer, productIds);
      Coupon coupon = null;
      int discount = 0;
      if (has(couponCode)) {
         coupon = this.coupons.validateDiscount(customer.getId(), couponCode, cart.subtotalCents());
         discount = coupon.compute(cart.subtotalCents());
      }

      int total = cart.subtotalCents() - discount;
      long balance = useBalance ? this.wallet.balance(customer.getId()) : 0L;
      if (total != 0 && (!useBalance || balance < (long)total)) {
         Instant expires = Instant.now().plus((long)this.props.orderExpiresMinutes(), ChronoUnit.MINUTES);
         if (useBalance && balance > 0L) {
            int fromBalance = (int)balance;
            StoreOrder mixed = this.fulfillment.createPendingWithBalance(customer.getId(), cart.products(), cart.subtotalCents(), discount, coupon, total - fromBalance, fromBalance, expires);
            return this.view(this.attachPix(mixed, customer, "CorePlugins - pedido #" + mixed.getId()));
         } else {
            StoreOrder order = new StoreOrder(customer.getId(), total, expires);
            order.setPurchase(cart.subtotalCents(), discount, coupon == null ? null : coupon.getId(), coupon == null ? null : coupon.getCode(), false);
            order = this.orders.save(order);

            for(Product p : cart.products()) {
               this.items.save(new OrderItem(order.getId(), p.getId(), p.getPriceCents()));
            }

            return this.view(this.attachPix(order, customer, "CorePlugins - pedido #" + order.getId()));
         }
      } else {
         StoreOrder paid = this.fulfillment.createPaidWithBalance(customer.getId(), cart.products(), cart.subtotalCents(), discount, coupon, total);
         return this.view(paid);
      }
   }

   public DepositQuote quoteDeposit(Customer customer, int amountCents, String couponCode) {
      checkDepositAmount(amountCents);
      int bonus = 0;
      String code = null;
      if (has(couponCode)) {
         Coupon c = this.coupons.validateBonus(customer.getId(), couponCode, amountCents);
         bonus = c.compute(amountCents);
         code = c.getCode();
      }

      return new DepositQuote(amountCents, bonus, amountCents + bonus, code);
   }

   public OrderView createDeposit(Customer customer, int amountCents, String couponCode) {
      checkDepositAmount(amountCents);
      Coupon coupon = null;
      int bonus = 0;
      if (has(couponCode)) {
         coupon = this.coupons.validateBonus(customer.getId(), couponCode, amountCents);
         bonus = coupon.compute(amountCents);
      }

      Instant expires = Instant.now().plus((long)this.props.orderExpiresMinutes(), ChronoUnit.MINUTES);
      StoreOrder order = new StoreOrder(customer.getId(), amountCents, expires);
      order.setDeposit(bonus, coupon == null ? null : coupon.getId(), coupon == null ? null : coupon.getCode());
      order = (StoreOrder)this.orders.save(order);
      return this.view(this.attachPix(order, customer, "CorePlugins - depósito #" + order.getId()));
   }

   private static void checkDepositAmount(int amountCents) {
      if (amountCents < 500 || amountCents > 200000) {
         String var10000 = String.format("%,d", 2000);
         throw ApiException.bad("O depósito deve ser de R$ 5 a R$ " + var10000.replace(',', '.') + ".");
      }
   }

   private StoreOrder attachPix(StoreOrder order, Customer customer, String desc) {
      try {
         PixCharge c = this.gateway.createPix(order.getId(), order.getTotalCents(), desc, customer.getEmail(), order.getExpiresAt());
         order.setPaymentId(c.paymentId());
         order.setPixCode(c.pixCode());
         order.setPixQrBase64(c.qrBase64());
         return (StoreOrder)this.orders.save(order);
      } catch (IOException e) {
         log.error("Falha ao criar PIX do pedido {}: {}", order.getId(), e.getMessage());
         this.fulfillment.setStatus(order.getId(), "CANCELLED");
         throw new ApiException(HttpStatus.BAD_GATEWAY, "Não foi possível gerar o PIX agora. Tente novamente em instantes.");
      }
   }

   public void releaseExpired(Long customerId) {
      for(StoreOrder o : this.orders.findByCustomerIdAndStatusAndExpiresAtBefore(customerId, "PENDING", Instant.now())) {
         if (o.getPartialBalanceCents() > 0) {
            this.refresh(o);
         }
      }

   }

   public List list(Long customerId) {
      this.releaseExpired(customerId);
      List<OrderView> out = new ArrayList<>();

      for(StoreOrder o : this.orders.findByCustomerIdOrderByCreatedAtDesc(customerId)) {
         out.add(this.view(o));
      }

      return out;
   }

   public OrderView get(Long customerId, Long orderId) {
      StoreOrder o = this.owned(customerId, orderId);
      if ("PENDING".equals(o.getStatus())) {
         o = this.refresh(o);
      }

      return this.view(o);
   }

   public OrderView simulatePay(Long customerId, Long orderId) {
      if (!this.gateway.simulated()) {
         throw new ApiException(HttpStatus.FORBIDDEN, "Pagamento simulado desativado.");
      } else {
         StoreOrder o = this.owned(customerId, orderId);
         return !"PENDING".equals(o.getStatus()) ? this.view(o) : this.view(this.fulfillment.markPaid(o.getId()));
      }
   }

   public void onPaymentNotification(String paymentId) {
      if (paymentId != null && !paymentId.isBlank()) {
         try {
            String ref = this.gateway.externalReference(paymentId);
            if (ref == null || !ref.matches("\\d{1,18}")) {
               return;
            }

            StoreOrder o = this.orders.findById(Long.parseLong(ref)).orElse(null);
            if (o == null || !paymentId.equals(o.getPaymentId())) {
               return;
            }

            if ("PENDING".equals(o.getStatus())) {
               this.refresh(o);
            } else if (!"PAID".equals(o.getStatus()) && !"CREDITED".equals(o.getStatus()) && this.gateway.state(paymentId) == PaymentState.APPROVED) {
               log.warn("Pedido {} estava {} mas o pagamento {} foi aprovado; liberando.", new Object[]{o.getId(), o.getStatus(), paymentId});
               this.fulfillment.markPaid(o.getId());
            }
         } catch (IOException e) {
            log.warn("Webhook: não consegui consultar o pagamento {}: {}", paymentId, e.getMessage());
         }

      }
   }

   private StoreOrder refresh(StoreOrder o) {
      try {
         if (o.getPaymentId() != null) {
            PaymentState s = this.gateway.state(o.getPaymentId());
            if (s == PaymentState.APPROVED) {
               return this.fulfillment.markPaid(o.getId());
            }

            if (s == PaymentState.REJECTED) {
               this.fulfillment.setStatus(o.getId(), "CANCELLED");
               return (StoreOrder)this.orders.findById(o.getId()).orElse(o);
            }
         }
      } catch (IOException e) {
         log.warn("Não consegui consultar o pagamento do pedido {}: {}", o.getId(), e.getMessage());
      }

      if (Instant.now().isAfter(o.getExpiresAt())) {
         this.fulfillment.setStatus(o.getId(), "EXPIRED");
         return (StoreOrder)this.orders.findById(o.getId()).orElse(o);
      } else {
         return o;
      }
   }

   private StoreOrder owned(Long customerId, Long orderId) {
      StoreOrder o = (StoreOrder)this.orders.findById(orderId).orElseThrow(() -> ApiException.notFound("Pedido não encontrado."));
      if (!o.getCustomerId().equals(customerId)) {
         throw ApiException.notFound("Pedido não encontrado.");
      } else {
         return o;
      }
   }

   private OrderView view(StoreOrder o) {
      List<ItemView> list = new ArrayList();

      for(OrderItem it : this.items.findByOrderId(o.getId())) {
         String name = this.products.findById(it.getProductId()).map(Product::getName).orElse(it.getProductId());
         list.add(new ItemView(it.getProductId(), name, it.getPriceCents()));
      }

      boolean pending = "PENDING".equals(o.getStatus());
      return new OrderView(o.getId(), o.getStatus(), o.getTotalCents(), pending ? o.getPixCode() : null, pending ? o.getPixQrBase64() : null, o.getCreatedAt(), o.getExpiresAt(), o.getPaidAt(), list, this.gateway.simulated(), o.getKind(), o.getSubtotalCents(), o.getDiscountCents(), o.getBonusCents(), o.getCouponCode(), o.isPaidWithBalance(), o.getBalanceCents());
   }

   public static record ItemView(String productId, String name, int priceCents) {
   }

   public static record OrderView(Long id, String status, int totalCents, String pixCode, String pixQrBase64, Instant createdAt, Instant expiresAt, Instant paidAt, List<ItemView> items, boolean simulated, String kind, int subtotalCents, int discountCents, int bonusCents, String couponCode, boolean paidWithBalance, int balanceCents) {
   }

   public static record Quote(int subtotalCents, int discountCents, int totalCents, String couponCode, long balanceCents, int balanceUsedCents, int pixCents) {
   }

   public static record DepositQuote(int amountCents, int bonusCents, int creditCents, String couponCode) {
   }

   private static record Cart(List<Product> products, int subtotalCents) {
   }
}
