package br.com.coreplugins.spawners.listener;

import br.com.coreplugins.spawners.SpawnersProduct;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.event.world.ChunkUnloadEvent;

public final class WorldListener implements Listener {
   private final SpawnersProduct plugin;

   public WorldListener(SpawnersProduct plugin) {
      this.plugin = plugin;
   }

   @EventHandler
   public void onLoad(ChunkLoadEvent e) {
      final Chunk c = e.getChunk();
      Bukkit.getScheduler().runTask(this.plugin.getLoader(), new Runnable() {
         public void run() {
            if (c.isLoaded()) {
               WorldListener.this.plugin.spawners().onChunkLoad(c);
            }

         }
      });
   }

   @EventHandler
   public void onUnload(ChunkUnloadEvent e) {
      this.plugin.spawners().onChunkUnload(e.getChunk());
   }
}
