package br.com.coreplugins.server.store.repo;

import br.com.coreplugins.server.store.model.BugReport;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;

public interface BugReportRepository extends JpaRepository<BugReport, Long> {

    List<BugReport> findTop100ByCustomerIdOrderByCreatedAtDesc(Long customerId);

    List<BugReport> findTop200ByOrderByCreatedAtDesc();

    List<BugReport> findTop200ByStatusOrderByCreatedAtDesc(String status);

    long countByCustomerIdAndCreatedAtAfter(Long customerId, Instant after);

    boolean existsByIdAndCustomerId(Long id, Long customerId);
}
