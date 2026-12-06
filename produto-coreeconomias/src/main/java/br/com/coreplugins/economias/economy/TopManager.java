package br.com.coreplugins.economias.economy;

import br.com.coreplugins.economias.storage.Storage;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class TopManager {
   private final Storage storage;
   private final CurrencyManager currencies;
   private final EconomyService service;
   private volatile Map<String, List<Storage.TopEntry>> cache = new HashMap<>();

   public TopManager(Storage storage, CurrencyManager currencies, EconomyService service) {
      this.storage = storage;
      this.currencies = currencies;
      this.service = service;
   }

   public void refresh() {
      Map<String, List<Storage.TopEntry>> next = new HashMap<>(this.cache);

      for(Currency c : this.currencies.all()) {
         List<Storage.TopEntry> list = this.storage.top(c.getId(), c.getTopSize());
         if (list != null) {
            next.put(c.getId(), list);
         }
      }

      this.cache = next;
   }

   public List<Storage.TopEntry> get(String currencyId) {
      List<Storage.TopEntry> list = this.cache.get(currencyId);
      return list == null ? Collections.emptyList() : list;
   }
}
