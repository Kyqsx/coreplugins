package br.com.coreplugins.server.store.repo;

import java.util.List;
import java.util.Optional;
import br.com.coreplugins.server.store.model.PluginReview;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PluginReviewRepository extends JpaRepository<PluginReview, Long> {
   List<PluginReview> findTop100ByProductIdAndHiddenFalseOrderByCreatedAtDesc(String productId);

   Optional<PluginReview> findByCustomerIdAndProductId(Long customerId, String productId);

   List<PluginReview> findTop300ByOrderByCreatedAtDesc();

   List<PluginReview> findTop300ByProductIdOrderByCreatedAtDesc(String productId);

   List<PluginReview> findTop300ByHiddenOrderByCreatedAtDesc(boolean hidden);

   List<PluginReview> findTop300ByProductIdAndHiddenOrderByCreatedAtDesc(String productId, boolean hidden);

   @Query("select r.rating, count(r) from PluginReview r where r.productId = :productId and r.hidden = false group by r.rating")
   List<Object[]> countByRating(@Param("productId") String productId);

   void deleteByCustomerId(Long customerId);

   @Modifying
   @Query("delete from PluginReview r where r.productId = :productId")
   void deleteByProductId(@Param("productId") String productId);
}
