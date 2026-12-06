package br.com.coreplugins.server.store.service;

import br.com.coreplugins.server.store.model.Checkin;
import br.com.coreplugins.server.store.model.CheckinConfig;
import br.com.coreplugins.server.store.repo.CheckinConfigRepository;
import br.com.coreplugins.server.store.repo.CheckinRepository;
import br.com.coreplugins.server.web.ApiException;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CheckinService {
   public static final ZoneId ZONE = ZoneId.of("America/Sao_Paulo");
   public static final int MAX_DAYS = 31;
   public static final long MAX_REWARD_CENTS = 50000L;
   private final CheckinConfigRepository configs;
   private final CheckinRepository checkins;
   private final WalletService wallet;

   public CheckinService(CheckinConfigRepository configs, CheckinRepository checkins, WalletService wallet) {
      this.configs = configs;
      this.checkins = checkins;
      this.wallet = wallet;
   }

   public Config config() {
      CheckinConfig c = (CheckinConfig)this.configs.findById(1L).orElseGet(CheckinConfig::new);
      return new Config(c.isEnabled(), parse(c.getRewards()), c.isResetOnMiss());
   }

   @Transactional
   public Config updateConfig(boolean enabled, List<Long> rewardsCents, boolean resetOnMiss) {
      if (rewardsCents != null && !rewardsCents.isEmpty() && rewardsCents.size() <= 31) {
         StringBuilder sb = new StringBuilder();

         for(Long v : rewardsCents) {
            if (v == null || v < 0L || v > 50000L) {
               throw ApiException.bad("Cada prêmio precisa estar entre R$ 0,00 e R$ 500,00.");
            }

            if (sb.length() > 0) {
               sb.append(',');
            }

            sb.append(v);
         }

         CheckinConfig c = (CheckinConfig)this.configs.findById(1L).orElseGet(CheckinConfig::new);
         c.setEnabled(enabled);
         c.setRewards(sb.toString());
         c.setResetOnMiss(resetOnMiss);
         this.configs.save(c);
         return this.config();
      } else {
         throw ApiException.bad("Informe de 1 a 31 dias de prêmio.");
      }
   }

   public View view(Long customerId) {
      Config cfg = this.config();
      LocalDate today = LocalDate.now(ZONE);
      Optional<Checkin> last = this.checkins.findTopByCustomerIdOrderByDayDesc(customerId);
      boolean claimed = last.isPresent() && !((Checkin)last.get()).getDay().isBefore(today);
      int streak = currentStreak(last, today, cfg.resetOnMiss());
      int n = cfg.rewardsCents().size();
      int day = claimed ? (streak - 1) % n + 1 : streak % n + 1;
      return new View(cfg.enabled(), claimed, streak, day, cfg.rewardsCents(), cfg.rewardsCents().get(day - 1));
   }

   @Transactional
   public Claimed claim(Long customerId) {
      Config cfg = this.config();
      if (!cfg.enabled()) {
         throw ApiException.bad("O check-in diário está desativado no momento.");
      } else {
         LocalDate today = LocalDate.now(ZONE);
         Optional<Checkin> last = this.checkins.findTopByCustomerIdOrderByDayDesc(customerId);
         if (last.isPresent() && !((Checkin)last.get()).getDay().isBefore(today)) {
            throw ApiException.bad("Você já fez o check-in de hoje. Volte amanhã!");
         } else {
            int streak = currentStreak(last, today, cfg.resetOnMiss()) + 1;
            int day = (streak - 1) % cfg.rewardsCents().size() + 1;
            long reward = cfg.rewardsCents().get(day - 1);
            this.checkins.saveAndFlush(new Checkin(customerId, today, streak, reward));
            if (reward > 0L) {
               this.wallet.credit(customerId, reward, "CHECKIN", "Check-in diário (dia " + streak + ")", (Long)null);
            }

            return new Claimed(reward, streak, day, this.wallet.balance(customerId));
         }
      }
   }

   private static int currentStreak(Optional<Checkin> last, LocalDate today, boolean resetOnMiss) {
      if (last.isEmpty()) {
         return 0;
      } else {
         LocalDate d = last.get().getDay();
         if (!d.isBefore(today.minusDays(1L))) {
            return last.get().getStreak();
         } else {
            return resetOnMiss ? 0 : last.get().getStreak();
         }
      }
   }

   private static List<Long> parse(String csv) {
      List<Long> out = new ArrayList<>();
      if (csv != null) {
         for(String part : csv.split(",")) {
            try {
               long v = Long.parseLong(part.trim());
               if (v >= 0L) {
                  out.add(v);
               }
            } catch (NumberFormatException var8) {
            }
         }
      }

      if (out.isEmpty()) {
         out.add(0L);
      }

      return out;
   }

   public static record Config(boolean enabled, List<Long> rewardsCents, boolean resetOnMiss) {
   }

   public static record View(boolean enabled, boolean claimedToday, int streak, int dayInCycle, List<Long> rewardsCents, long todayRewardCents) {
   }

   public static record Claimed(long rewardCents, int streak, int dayInCycle, long balanceCents) {
   }
}
