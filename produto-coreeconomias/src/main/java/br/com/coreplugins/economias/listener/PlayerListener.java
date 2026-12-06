package br.com.coreplugins.economias.listener;

import br.com.coreplugins.economias.EconomiasProduct;
import java.util.UUID;
import java.util.logging.Level;
import org.bukkit.Bukkit;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent.Result;

public final class PlayerListener implements Listener {
   private final EconomiasProduct plugin;

   public PlayerListener(EconomiasProduct plugin) {
      this.plugin = plugin;
   }

   @EventHandler(
      priority = EventPriority.HIGHEST
   )
   public void onPreLogin(AsyncPlayerPreLoginEvent e) {
      if (e.getLoginResult() == Result.ALLOWED) {
         try {
            this.plugin.getService().load(e.getUniqueId(), e.getName());
         } catch (Exception ex) {
            this.plugin.getLogger().log(Level.SEVERE, "Falha ao carregar os saldos de " + e.getName(), ex);
            e.disallow(Result.KICK_OTHER, this.plugin.getMessages().get("load-failed"));
         }

      }
   }

   @EventHandler(
      priority = EventPriority.MONITOR
   )
   public void onQuit(PlayerQuitEvent e) {
      final UUID id = e.getPlayer().getUniqueId();

      try {
         Bukkit.getScheduler().runTaskAsynchronously(this.plugin.getLoader(), new Runnable() {
            public void run() {
               PlayerListener.this.plugin.getService().unload(id);
            }
         });
      } catch (RuntimeException var4) {
      }

   }
}
