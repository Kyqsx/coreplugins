package br.com.coreplugins.server.store.repo;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import br.com.coreplugins.server.store.model.StoreOrder;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface StoreOrderRepository extends JpaRepository<StoreOrder, Long> {
   List<StoreOrder> findByCustomerIdOrderByCreatedAtDesc(Long customerId);

   Optional<StoreOrder> findByPaymentId(String paymentId);

   @Modifying(
      flushAutomatically = true
   )
   @Query("update StoreOrder o set o.status = 'PAID', o.paidAt = :now where o.id = :id and o.status not in ('PAID', 'CREDITED')")
   int claimPaid(@Param("id") Long id, @Param("now") Instant now);

   @Modifying(
      flushAutomatically = true,
      clearAutomatically = true
   )
   @Query("update StoreOrder o set o.status = :status where o.id = :id and o.status = 'PENDING'")
   int claimStatus(@Param("id") Long id, @Param("status") String status);

   List<StoreOrder> findByCustomerIdAndStatusAndExpiresAtBefore(Long customerId, String status, Instant now);

   @Query("select count(o) from StoreOrder o where o.customerId = :customerId and o.couponId = :couponId and (o.status = 'PAID' or (o.status = 'PENDING' and o.expiresAt > :now))")
   long countCouponUses(@Param("customerId") Long customerId, @Param("couponId") Long couponId, @Param("now") Instant now);
}
