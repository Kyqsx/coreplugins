package br.com.coreplugins.server.repo;

import java.util.Optional;
import br.com.coreplugins.server.model.EmailVerificationToken;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface EmailVerificationTokenRepository extends JpaRepository<EmailVerificationToken, Long> {
   Optional<EmailVerificationToken> findByTokenHash(String tokenHash);

   @Modifying(
      flushAutomatically = true
   )
   @Query("delete from EmailVerificationToken t where t.customerId = :customerId")
   void deleteByCustomerId(@Param("customerId") Long customerId);
}
