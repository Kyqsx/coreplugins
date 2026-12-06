package br.com.coreplugins.server.store.service;

import br.com.coreplugins.server.store.model.Coupon;
import br.com.coreplugins.server.store.repo.CouponRepository;
import br.com.coreplugins.server.store.repo.StoreOrderRepository;
import br.com.coreplugins.server.web.ApiException;
import java.time.Instant;
import java.util.Locale;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;

@Service
public class CouponService {
   private static final Pattern CODE = Pattern.compile("^[A-Z0-9_-]{3,32}$");
   private static final String GENERIC = "Cupom inválido ou expirado.";
   private final CouponRepository coupons;
   private final StoreOrderRepository orders;

   public CouponService(CouponRepository coupons, StoreOrderRepository orders) {
      this.coupons = coupons;
      this.orders = orders;
   }

   public static String normalize(String code) {
      return code == null ? "" : code.trim().toUpperCase(Locale.ROOT);
   }

   public Coupon validateDiscount(Long customerId, String code, int subtotalCents) {
      return this.validate(customerId, code, "DISCOUNT", subtotalCents, "compra");
   }

   public Coupon validateBonus(Long customerId, String code, int depositCents) {
      return this.validate(customerId, code, "DEPOSIT_BONUS", depositCents, "depósito");
   }

   private Coupon validate(Long customerId, String raw, String kind, int baseCents, String what) {
      String code = normalize(raw);
      Coupon c = CODE.matcher(code).matches() ? this.coupons.findByCode(code).orElse(null) : null;
      Instant now = Instant.now();
      if (c != null && c.isActive() && kind.equals(c.getKind()) && (c.getExpiresAt() == null || c.getExpiresAt().isAfter(now))) {
         if (c.getMaxUses() != null && c.getUsedCount() >= c.getMaxUses()) {
            throw ApiException.bad("Este cupom já atingiu o limite de usos.");
         } else {
            int perCustomer = c.getMaxUsesPerCustomer() == null ? 1 : c.getMaxUsesPerCustomer();
            if (this.orders.countCouponUses(customerId, c.getId(), now) >= (long)perCustomer) {
               throw ApiException.bad("Você já usou este cupom.");
            } else if (baseCents < c.getMinCents()) {
               throw ApiException.bad("Este cupom vale para " + what + " a partir de R$ " + String.format(Locale.forLanguageTag("pt-BR"), "%.2f", (double)c.getMinCents() / (double)100.0F) + ".");
            } else if (c.compute(baseCents) <= 0) {
               throw ApiException.bad("Cupom inválido ou expirado.");
            } else {
               return c;
            }
         }
      } else {
         throw ApiException.bad("Cupom inválido ou expirado.");
      }
   }

   public Coupon create(CouponReq r) {
      String code = normalize(r.code());
      if (!CODE.matcher(code).matches()) {
         throw ApiException.bad("Código: 3 a 32 caracteres (letras, números, - ou _).");
      } else if (this.coupons.existsByCode(code)) {
         throw ApiException.bad("Já existe um cupom com este código.");
      } else if (!"DISCOUNT".equals(r.kind()) && !"DEPOSIT_BONUS".equals(r.kind())) {
         throw ApiException.bad("Tipo de cupom inválido.");
      } else if (!"PERCENT".equals(r.valueType()) && !"FIXED".equals(r.valueType())) {
         throw ApiException.bad("Forma do valor inválida (percentual ou fixo).");
      } else {
         int value = r.value() == null ? 0 : r.value();
         if (value <= 0) {
            throw ApiException.bad("Informe o valor do cupom.");
         } else {
            if ("PERCENT".equals(r.valueType())) {
               int max = "DISCOUNT".equals(r.kind()) ? 100 : 200;
               if (value > max) {
                  throw ApiException.bad("Percentual máximo: " + max + "%.");
               }
            } else if (value > 10000000) {
               throw ApiException.bad("Valor grande demais.");
            }

            int min = r.minCents() == null ? 0 : r.minCents();
            if (min >= 0 && min <= 100000000) {
               if (r.capCents() != null && r.capCents() <= 0) {
                  throw ApiException.bad("O teto precisa ser maior que zero (ou deixe em branco).");
               } else if (r.maxUses() != null && r.maxUses() <= 0) {
                  throw ApiException.bad("O limite de usos precisa ser maior que zero (ou deixe em branco).");
               } else if (r.maxUsesPerCustomer() != null && r.maxUsesPerCustomer() <= 0) {
                  throw ApiException.bad("O limite por cliente precisa ser maior que zero (ou deixe em branco).");
               } else if (r.expiresAt() != null && !r.expiresAt().isAfter(Instant.now())) {
                  throw ApiException.bad("A validade precisa estar no futuro.");
               } else {
                  int perCustomer = r.maxUsesPerCustomer() == null ? 1 : r.maxUsesPerCustomer();
                  return this.coupons.save(new Coupon(code, r.kind(), r.valueType(), value, min, r.capCents(), r.maxUses(), perCustomer, r.expiresAt()));
               }
            } else {
               throw ApiException.bad("Valor mínimo inválido.");
            }
         }
      }
   }

   public static record CouponReq(String code, String kind, String valueType, Integer value, Integer minCents, Integer capCents, Integer maxUses, Integer maxUsesPerCustomer, Instant expiresAt) {
   }
}
