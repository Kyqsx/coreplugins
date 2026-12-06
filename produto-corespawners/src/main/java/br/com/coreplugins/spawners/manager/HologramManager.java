package br.com.coreplugins.spawners.manager;

import br.com.coreplugins.spawners.SpawnersProduct;
import br.com.coreplugins.spawners.model.Spawner;
import br.com.coreplugins.spawners.model.SpawnerType;
import br.com.coreplugins.spawners.util.Compat;
import br.com.coreplugins.spawners.util.Text;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.ArmorStand;

public final class HologramManager {
   private final SpawnersProduct plugin;
   private final Map<Long, List<ArmorStand>> lines = new HashMap();

   public HologramManager(SpawnersProduct plugin) {
      this.plugin = plugin;
   }

   public void update(Spawner s) {
      SpawnerType t = this.plugin.types().get(s.typeId);
      World w = s.world();
      if (t != null && w != null && t.hologramEnabled && s.hologram && w.isChunkLoaded(s.chunkX(), s.chunkZ())) {
         List<String> text = Text.render(t.hologramLines, this.plugin.spawners().vars(s));
         List<ArmorStand> cur = this.lines.get(s.id);
         boolean reuse = cur != null && cur.size() == text.size();
         if (reuse) {
            for(ArmorStand a : cur) {
               if (!a.isValid()) {
                  reuse = false;
                  break;
               }
            }
         }

         if (reuse) {
            for(int i = 0; i < text.size(); ++i) {
               cur.get(i).setCustomName(text.get(i));
            }

         } else {
            this.remove(s);
            List<ArmorStand> created = new ArrayList();
            double top = (double)s.y + t.hologramOffset;

            for(int i = 0; i < text.size(); ++i) {
               Location loc = new Location(w, (double)s.x + (double)0.5F, top + (double)(text.size() - 1 - i) * 0.27, (double)s.z + (double)0.5F);

               try {
                  ArmorStand a = (ArmorStand)w.spawn(loc, ArmorStand.class);
                  a.setVisible(false);
                  a.setGravity(false);
                  a.setCustomNameVisible(true);
                  a.setCustomName(text.get(i));
                  a.setSmall(true);
                  a.setBasePlate(false);

                  try {
                     a.setMarker(true);
                  } catch (Throwable var14) {
                  }

                  Compat.tag(a);
                  created.add(a);
               } catch (Throwable t2) {
                  this.plugin.getLogger().warning("Não foi possível criar o holograma: " + t2);
                  break;
               }
            }

            this.lines.put(s.id, created);
         }
      } else {
         this.remove(s);
      }
   }

   public void remove(Spawner s) {
      List<ArmorStand> cur = this.lines.remove(s.id);
      if (cur != null) {
         for(ArmorStand a : cur) {
            a.remove();
         }
      }

   }

   public void removeAll() {
      for(List<ArmorStand> l : this.lines.values()) {
         for(ArmorStand a : l) {
            a.remove();
         }
      }

      this.lines.clear();
   }
}
