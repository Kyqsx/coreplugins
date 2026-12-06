package br.com.coreplugins.server.store.service;

import br.com.coreplugins.server.repo.CustomerRepository;
import br.com.coreplugins.server.store.model.WalletTx;
import br.com.coreplugins.server.store.repo.WalletTxRepository;
import br.com.coreplugins.server.web.ApiException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class WalletService {
   private final CustomerRepository customers;
   private final WalletTxRepository txs;

   public WalletService(CustomerRepository customers, WalletTxRepository txs) {
      this.customers = customers;
      this.txs = txs;
   }

   public long balance(Long customerId) {
      return this.customers.findBalance(customerId).orElse(0L);
   }

   public WalletView view(Long customerId) {
      List<TxView> out = new ArrayList<>();

      for(WalletTx t : this.txs.findTop100ByCustomerIdOrderByIdDesc(customerId)) {
         out.add(new TxView(t.getId(), t.getType(), t.getAmountCents(), t.getDescription(), t.getOrderId(), t.getCreatedAt()));
      }

      return new WalletView(this.balance(customerId), out);
   }

   @Transactional
   public void credit(Long customerId, long cents, String type, String description, Long orderId) {
      if (cents <= 0L) {
         throw new IllegalArgumentException("Valor inválido.");
      } else if (this.customers.credit(customerId, cents) == 0) {
         throw ApiException.notFound("Cliente não existe.");
      } else {
         this.txs.save(new WalletTx(customerId, type, cents, description, orderId));
      }
   }

   @Transactional
   public void debit(Long customerId, long cents, String type, String description, Long orderId) {
      if (cents <= 0L) {
         throw new IllegalArgumentException("Valor inválido.");
      } else if (this.customers.debit(customerId, cents) == 0) {
         throw ApiException.bad("Saldo insuficiente.");
      } else {
         this.txs.save(new WalletTx(customerId, type, -cents, description, orderId));
      }
   }

   @Transactional
   public boolean tryDebit(Long customerId, long cents, String type, String description, Long orderId) {
      if (cents > 0L && this.customers.debit(customerId, cents) != 0) {
         this.txs.save(new WalletTx(customerId, type, -cents, description, orderId));
         return true;
      } else {
         return false;
      }
   }

   @Transactional
   public long adjust(Long customerId, long cents, String note) {
      if (cents == 0L) {
         throw ApiException.bad("Informe um valor diferente de zero.");
      } else if (Math.abs(cents) > 100000000L) {
         throw ApiException.bad("Valor grande demais.");
      } else {
         String text = note != null && !note.isBlank() ? "Ajuste do administrador: " + note.trim() : "Ajuste do administrador";
         if (cents > 0L) {
            this.credit(customerId, cents, "ADMIN_CREDIT", text, (Long)null);
         } else {
            this.debit(customerId, -cents, "ADMIN_DEBIT", text, (Long)null);
         }

         return this.balance(customerId);
      }
   }

   public static record TxView(Long id, String type, long amountCents, String description, Long orderId, Instant createdAt) {
   }

   public static record WalletView(long balanceCents, List transactions) {
   }
}
