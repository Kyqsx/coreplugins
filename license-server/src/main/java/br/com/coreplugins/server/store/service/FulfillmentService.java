package br.com.coreplugins.server.store.service;

import br.com.coreplugins.server.model.Product;
import br.com.coreplugins.server.repo.ProductRepository;
import br.com.coreplugins.server.store.model.Coupon;
import br.com.coreplugins.server.store.model.Entitlement;
import br.com.coreplugins.server.store.model.OrderItem;
import br.com.coreplugins.server.store.model.StoreOrder;
import br.com.coreplugins.server.store.repo.CouponRepository;
import br.com.coreplugins.server.store.repo.EntitlementRepository;
import br.com.coreplugins.server.store.repo.OrderItemRepository;
import br.com.coreplugins.server.store.repo.StoreOrderRepository;
import java.time.Instant;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class FulfillmentService {
   private final StoreOrderRepository orders;
   private final OrderItemRepository items;
   private final EntitlementRepository entitlements;
   private final ProductRepository products;
   private final WalletService wallet;
   private final CouponRepository coupons;

   public FulfillmentService(StoreOrderRepository orders, OrderItemRepository items, EntitlementRepository entitlements, ProductRepository products, WalletService wallet, CouponRepository coupons) {
      this.products = products;
      this.orders = orders;
      this.items = items;
      this.entitlements = entitlements;
      this.wallet = wallet;
      this.coupons = coupons;
   }

   @Transactional
   public StoreOrder markPaid(Long orderId) {
      if (this.orders.claimPaid(orderId, Instant.now()) == 0) {
         return this.orders.findById(orderId).orElseThrow();
      } else {
         StoreOrder o = this.orders.findById(orderId).orElseThrow();
         if (o.isBalanceRefunded() && o.getPartialBalanceCents() > 0) {
            if (!this.wallet.tryDebit(o.getCustomerId(), (long)o.getPartialBalanceCents(), "PURCHASE", "Parte paga com saldo (pedido #" + o.getId() + ", PIX pago após expirar)", o.getId())) {
               o.setStatus("CREDITED");
               this.orders.save(o);
               this.wallet.credit(o.getCustomerId(), (long)o.getTotalCents(), "DEPOSIT", "PIX pago após o pedido #" + o.getId() + " expirar (convertido em saldo)", o.getId());
               return o;
            }

            o.setBalanceRefunded(false);
            this.orders.save(o);
         }

         this.applyPaidEffects(o);
         return o;
      }
   }

   @Transactional
   public StoreOrder createPendingWithBalance(Long customerId, List<Product> chosen, int subtotalCents, int discountCents, Coupon coupon, int pixCents, int balanceCents, Instant expiresAt) {
      StoreOrder o = new StoreOrder(customerId, pixCents, expiresAt);
      o.setPurchase(subtotalCents, discountCents, coupon == null ? null : coupon.getId(), coupon == null ? null : coupon.getCode(), false);
      o.setPartialBalance(balanceCents);
      o = this.orders.save(o);

      for(Product p : chosen) {
         this.items.save(new OrderItem(o.getId(), p.getId(), p.getPriceCents()));
      }

      this.wallet.debit(customerId, (long)balanceCents, "PURCHASE", "Parte paga com saldo (pedido #" + o.getId() + ")", o.getId());
      return o;
   }

   @Transactional
   public StoreOrder createPaidWithBalance(Long customerId, List<Product> chosen, int subtotalCents, int discountCents, Coupon coupon, int payCents) {
      StoreOrder o = new StoreOrder(customerId, payCents, Instant.now());
      o.setPurchase(subtotalCents, discountCents, coupon == null ? null : coupon.getId(), coupon == null ? null : coupon.getCode(), payCents > 0);
      o.setStatus("PAID");
      o.setPaidAt(Instant.now());
      o = this.orders.save(o);

      for(Product p : chosen) {
         this.items.save(new OrderItem(o.getId(), p.getId(), p.getPriceCents()));
      }

      if (payCents > 0) {
         this.wallet.debit(customerId, (long)payCents, "PURCHASE", "Compra (pedido #" + o.getId() + ")", o.getId());
      }

      this.applyPaidEffects(o);
      return o;
   }

   private void applyPaidEffects(StoreOrder o) {
      if (o.isDeposit()) {
         this.wallet.credit(o.getCustomerId(), (long)o.getTotalCents(), "DEPOSIT", "Depósito via PIX (pedido #" + o.getId() + ")", o.getId());
         if (o.getBonusCents() > 0) {
            String why = o.getCouponCode() == null ? "" : " (cupom " + o.getCouponCode() + ")";
            this.wallet.credit(o.getCustomerId(), (long)o.getBonusCents(), "BONUS", "Bônus de depósito" + why, o.getId());
         }
      } else {
         for(OrderItem it : this.items.findByOrderId(o.getId())) {
            if (this.products.existsById(it.getProductId()) && !this.entitlements.existsByCustomerIdAndProductId(o.getCustomerId(), it.getProductId())) {
               this.entitlements.save(new Entitlement(o.getCustomerId(), it.getProductId(), o.getId()));
            }
         }
      }

      if (o.getCouponId() != null) {
         this.coupons.incrementUsed(o.getCouponId());
      }

   }

   @Transactional
   public void setStatus(Long orderId, String status) {
      if (this.orders.claimStatus(orderId, status) != 0) {
         StoreOrder o = this.orders.findById(orderId).orElseThrow();
         if (!o.isDeposit() && o.getPartialBalanceCents() > 0 && !o.isBalanceRefunded()) {
            this.wallet.credit(o.getCustomerId(), (long)o.getPartialBalanceCents(), "REFUND", "Saldo devolvido (pedido #" + o.getId() + " não foi pago)", o.getId());
            o.setBalanceRefunded(true);
            this.orders.save(o);
         }

      }
   }
}
