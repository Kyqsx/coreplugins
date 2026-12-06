package br.com.coreplugins.server.store.repo;

import java.util.Optional;
import br.com.coreplugins.server.store.model.Checkin;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CheckinRepository extends JpaRepository<Checkin, Long> {
   Optional<Checkin> findTopByCustomerIdOrderByDayDesc(Long customerId);

   void deleteByCustomerId(Long customerId);
}
