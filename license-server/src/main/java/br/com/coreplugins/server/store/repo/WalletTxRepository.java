package br.com.coreplugins.server.store.repo;

import java.util.List;
import br.com.coreplugins.server.store.model.WalletTx;
import org.springframework.data.jpa.repository.JpaRepository;

public interface WalletTxRepository extends JpaRepository<WalletTx, Long> {
   List<WalletTx> findTop100ByCustomerIdOrderByIdDesc(Long customerId);
}
