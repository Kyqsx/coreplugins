package br.com.coreplugins.server.store.repo;

import java.util.List;
import br.com.coreplugins.server.store.model.Entitlement;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EntitlementRepository extends JpaRepository<Entitlement, Long> {
   List<Entitlement> findByCustomerId(Long customerId);

   void deleteByProductId(String productId);

   void deleteByCustomerId(Long customerId);

   void deleteByCustomerIdAndProductId(Long customerId, String productId);

   boolean existsByCustomerIdAndProductId(Long customerId, String productId);
}
