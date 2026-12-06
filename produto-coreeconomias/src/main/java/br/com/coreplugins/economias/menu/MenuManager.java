package br.com.coreplugins.economias.menu;

import br.com.coreplugins.economias.EconomiasProduct;
import br.com.coreplugins.economias.economy.Currency;
import br.com.coreplugins.economias.util.Amounts;
import br.com.coreplugins.economias.util.Heads;
import br.com.coreplugins.economias.util.Yml;
import br.com.coreplugins.economias.util.YmlEdit;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.OpenOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

public final class MenuManager implements Listener {
   private static final long PROMPT_TTL_MS = 60000L;
   private static final String DEFAULT_NAME_HEAD = "http://textures.minecraft.net/texture/1a2e6edb31749ac09547a2fb930ecbedb14d14cd78996c9fb51ab7d399c734ee";
   private static final int PAGE_SIZE = 28;
   private static final int[] ECON_SLOTS = buildEconSlots();
   private final EconomiasProduct plugin;
   private final Map prompts = new ConcurrentHashMap();
   private final Map warnedHeads = new ConcurrentHashMap();

   private static int[] buildEconSlots() {
      int[] slots = new int[28];
      int n = 0;

      for(int row = 1; row <= 4; ++row) {
         for(int col = 1; col <= 7; ++col) {
            slots[n++] = row * 9 + col;
         }
      }

      return slots;
   }

   private static int economyIndex(int slot) {
      for(int i = 0; i < ECON_SLOTS.length; ++i) {
         if (ECON_SLOTS[i] == slot) {
            return i;
         }
      }

      return -1;
   }

   public MenuManager(EconomiasProduct plugin) {
      this.plugin = plugin;
   }

   public void openMain(Player p, int page) {
      List<Currency> list = new ArrayList(this.plugin.getCurrencies().all());
      int pages = Math.max(1, (list.size() + 28 - 1) / 28);
      page = Math.max(0, Math.min(page, pages - 1));
      Holder h = new Holder(MenuManager.Kind.MAIN, (String)null, page);
      Inventory inv = Bukkit.createInventory(h, 54, color("&8Economias &7» &8" + (page + 1) + "/" + pages));
      h.inventory = inv;
      String vault = this.plugin.getConfig().getString("vault-currency", "");
      inv.setItem(4, item(Material.NETHER_STAR, "&b&lCoreEconomias", "&7Gerencie as moedas do servidor."));
      if (list.isEmpty()) {
         inv.setItem(22, item(Material.BARRIER, "&c&lNenhuma economia", "&7Use &fNova economia &7para criar a primeira."));
      }

      for(int i = 0; i < 28 && page * 28 + i < list.size(); ++i) {
         Currency c = (Currency)list.get(page * 28 + i);
         boolean isVault = c.getId().equalsIgnoreCase(vault);
         List<String> lore = new ArrayList();
         lore.add(" &8• &7Comando: &f/" + c.getCommandName());
         lore.add(" &8• &7Formato: &f" + c.getFormat().name());
         lore.add(" &8• &7Saldo inicial: &f" + c.format(c.getDefaultBalance()));
         lore.add(" &8• &7Pagamentos: " + (c.isPayEnabled() ? "&a&lLIGADO" : "&c&lDESLIGADO"));
         if (isVault) {
            lore.add("");
            lore.add(" &8• &bEconomia do Vault");
         }

         lore.add("");
         lore.add("&e» Clique para configurar");
         inv.setItem(ECON_SLOTS[i], item(isVault ? Material.PAPER : Material.PAPER, "&6&l" + c.getId().toUpperCase(Locale.ROOT), (String[])lore.toArray(new String[0])));
      }

      if (page > 0) {
         inv.setItem(45, item(Material.ARROW, "&e&l« Página anterior"));
      }

      inv.setItem(47, item(Material.ANVIL, "&a&lNova economia", "&7Cria uma economia a partir do modelo.", "", "&e» Clique e digite o nome no chat"));
      inv.setItem(49, item(Material.BARRIER, "&c&lFechar"));
      inv.setItem(51, item(Material.HOPPER, "&b&lRecarregar", "&7Relê as economias dos arquivos .yml."));
      if (page < pages - 1) {
         inv.setItem(53, item(Material.ARROW, "&e&lPróxima página »"));
      }

      p.openInventory(inv);
   }

   public void openEdit(Player p, String id) {
      Currency c = this.plugin.getCurrencies().get(id);
      if (c == null) {
         this.openMain(p, 0);
      } else {
         Holder h = new Holder(MenuManager.Kind.EDIT, c.getId(), 0);
         String shortId = c.getId().length() > 14 ? c.getId().substring(0, 14) : c.getId();
         Inventory inv = Bukkit.createInventory(h, 36, color("&8Editar &7» &8" + shortId.toUpperCase(Locale.ROOT)));
         h.inventory = inv;
         boolean vault = c.getId().equalsIgnoreCase(this.plugin.getConfig().getString("vault-currency", ""));
         String click = "&e» Clique para alterar";
         inv.setItem(4, this.headItem("info", Material.PAPER, "&6&l" + c.getId().toUpperCase(Locale.ROOT), " &8• &7Comando: &f/" + c.getCommandName(), vault ? " &8• &b&lEconomia do Vault" : "&7Edite as opções abaixo."));
         inv.setItem(10, this.headItem("name", Material.NAME_TAG, "&6&lNome (singular)", " &8• &7Atual: &f" + c.getSingular(), "", click));
         inv.setItem(11, this.headItem("name", Material.NAME_TAG, "&6&lNome (plural)", " &8• &7Atual: &f" + c.getPlural(), "", click));
         inv.setItem(12, this.headItem("format", Material.PAPER, "&6&lFormato dos valores", " &8• &7Atual: &f" + c.getFormat().name(), " &8• &7Exemplo: &f" + (c.getFormat() == Currency.Format.LETTER ? "1.5K, 2M" : "1.500, 2.000.000"), "", "&e» Clique para alternar"));
         inv.setItem(13, this.headItem("initial-balance", Material.GOLD_NUGGET, "&6&lSaldo inicial", " &8• &7Atual: &f" + c.format(c.getDefaultBalance()), "&7Para quem entra pela primeira vez.", "", click));
         inv.setItem(14, this.headItem("command", Material.COMPASS, "&6&lComando", " &8• &7Atual: &f/" + c.getCommandName(), "", click));
         inv.setItem(15, this.headItem("aliases", Material.BOOK, "&6&lApelidos do comando", " &8• &7Atual: &f" + (c.getAliases().isEmpty() ? "Nenhum" : join(c.getAliases())), "", click));
         inv.setItem(16, this.headItem("delay", Material.IRON_INGOT, "&6&lIntervalo entre usos", " &8• &7Atual: &f" + c.getCommandDelay() + "s", "&7Deixe 0 para sem limite.", "", click));
         inv.setItem(19, this.toggle("&a&lPagamentos entre jogadores", c.isPayEnabled(), "&7Liga/desliga o /" + c.getCommandName() + " pagar."));
         inv.setItem(20, this.headItem("pay-min", Material.GOLD_NUGGET, "&a&lValor mínimo por pagamento", " &8• &7Atual: &f" + c.format(c.getMinPay()), "", click));
         inv.setItem(21, this.toggle("&a&lBloquear pagar offline", c.isBlockOfflinePay(), "&7Se ligado, só paga jogadores online."));
         inv.setItem(24, this.toggle("&e&lTOP em GUI", c.isTopGui(), "&7Desligado: o /" + c.getCommandName() + " top mostra no chat."));
         inv.setItem(22, this.headItem("top-size", Material.CHEST, "&e&lTamanho do TOP", " &8• &7Atual: &f" + c.getTopSize(), "&7De 1 a 50 posições (14 por página na GUI).", "", click));
         inv.setItem(23, this.headItem("vault", Material.DIAMOND, "&b&lEconomia do Vault", vault ? " &8• &aEsta é a economia do Vault." : " &8• &7Não é a economia do Vault.", "&7Troca exige reiniciar o servidor.", "", vault ? "&8" : "&e» Clique para usar esta"));
         inv.setItem(31, this.headItem("back", Material.ARROW, "&e&l« Voltar"));
         p.openInventory(inv);
      }
   }

   @EventHandler
   public void onClick(InventoryClickEvent e) {
      Inventory top = e.getInventory();
      if (top.getHolder() instanceof Holder) {
         e.setCancelled(true);
         if (e.getWhoClicked() instanceof Player) {
            Player p = (Player)e.getWhoClicked();
            int slot = e.getRawSlot();
            if (slot >= 0 && slot < top.getSize() && top.getItem(slot) != null) {
               if (!canUse(p)) {
                  p.closeInventory();
                  this.plugin.getMessages().send(p, "permission");
               } else {
                  Holder h = (Holder)top.getHolder();

                  try {
                     if (h.kind == MenuManager.Kind.MAIN) {
                        this.clickMain(p, h, slot);
                     } else {
                        this.clickEdit(p, h, slot);
                     }
                  } catch (Exception ex) {
                     this.plugin.getLogger().log(Level.SEVERE, "Erro no menu de economias", ex);
                     p.sendMessage(color("&cErro interno no menu. Veja o console."));
                  }

               }
            }
         }
      }
   }

   @EventHandler
   public void onDrag(InventoryDragEvent e) {
      if (e.getInventory().getHolder() instanceof Holder) {
         e.setCancelled(true);
      }

   }

   private void clickMain(Player p, Holder h, int slot) {
      if (slot == 45) {
         if (h.page > 0) {
            this.later(p, h.page - 1, (String)null);
         }
      } else if (slot == 53) {
         int pages = Math.max(1, (this.plugin.getCurrencies().all().size() + 28 - 1) / 28);
         if (h.page < pages - 1) {
            this.later(p, h.page + 1, (String)null);
         }
      } else if (slot == 49) {
         p.closeInventory();
      } else if (slot == 51) {
         this.plugin.getCurrencies().reload();
         p.sendMessage(color("&aArquivos recarregados."));
         this.later(p, h.page, (String)null);
      } else if (slot == 47) {
         this.askChat(p, "new", (String)null, "o nome da nova economia (letras minúsculas, números e _; até 24)");
      } else {
         int idx = economyIndex(slot);
         if (idx >= 0) {
            List<Currency> list = new ArrayList(this.plugin.getCurrencies().all());
            int index = h.page * 28 + idx;
            if (index < list.size()) {
               this.later(p, -1, ((Currency)list.get(index)).getId());
            }
         }
      }

   }

   private void clickEdit(Player p, Holder h, int slot) {
      String id = h.currency;
      Currency c = this.plugin.getCurrencies().get(id);
      if (c == null) {
         this.later(p, 0, (String)null);
      } else {
         switch (slot) {
            case 10:
               this.askChat(p, "singular", id, "o nome no singular (ex.: coin)");
               break;
            case 11:
               this.askChat(p, "plural", id, "o nome no plural (ex.: coins)");
               break;
            case 12:
               this.save(p, id, "format", c.getFormat() == Currency.Format.LETTER ? "NUMBER" : "LETTER");
               break;
            case 13:
               this.askChat(p, "default", id, "o saldo inicial (ex.: 0, 1000, 2.5k)");
               break;
            case 14:
               this.askChat(p, "command", id, "o nome do comando, sem a barra (ex.: coins)");
               break;
            case 15:
               this.askChat(p, "aliases", id, "os apelidos separados por vírgula (ex.: moedas, money) ou 'nenhum'");
               break;
            case 16:
               this.askChat(p, "delay", id, "os segundos entre usos (0 a 3600)");
            case 17:
            case 18:
            case 25:
            case 26:
            case 27:
            case 28:
            case 29:
            case 30:
            default:
               break;
            case 19:
               this.save(p, id, "pay.enabled", String.valueOf(!c.isPayEnabled()));
               break;
            case 20:
               this.askChat(p, "minpay", id, "o valor mínimo por pagamento (ex.: 1, 500, 1k)");
               break;
            case 21:
               this.save(p, id, "pay.block-offline", String.valueOf(!c.isBlockOfflinePay()));
               break;
            case 22:
               this.askChat(p, "top", id, "o tamanho do TOP (1 a 50)");
               break;
            case 23:
               this.setVault(p, id);
               break;
            case 24:
               this.save(p, id, "top.gui", String.valueOf(!c.isTopGui()));
               break;
            case 31:
               this.later(p, 0, (String)null);
         }

      }
   }

   private void askChat(Player p, String field, String currency, String what) {
      this.prompts.put(p.getUniqueId(), new Prompt(field, currency));
      p.closeInventory();
      p.sendMessage(color("&eDigite no chat " + what + "."));
      p.sendMessage(color("&7Digite &fcancelar &7para desistir (expira em 60s)."));
   }

   @EventHandler(
      priority = EventPriority.LOWEST
   )
   public void onChat(AsyncPlayerChatEvent e) {
      final Player p = e.getPlayer();
      Prompt prompt = (Prompt)this.prompts.get(p.getUniqueId());
      if (prompt != null) {
         if (System.currentTimeMillis() > prompt.expires) {
            this.prompts.remove(p.getUniqueId());
         } else {
            e.setCancelled(true);
            final String text = e.getMessage().trim();
            Bukkit.getScheduler().runTask(this.plugin.getLoader(), new Runnable() {
               public void run() {
                  MenuManager.this.handlePrompt(p, text);
               }
            });
         }
      }
   }

   @EventHandler
   public void onQuit(PlayerQuitEvent e) {
      this.prompts.remove(e.getPlayer().getUniqueId());
   }

   private void handlePrompt(Player p, String text) {
      Prompt pr = (Prompt)this.prompts.remove(p.getUniqueId());
      if (pr != null && p.isOnline()) {
         if (!canUse(p)) {
            this.plugin.getMessages().send(p, "permission");
         } else if (!text.equalsIgnoreCase("cancelar") && !text.equalsIgnoreCase("cancel")) {
            String id = pr.currency;
            String error = null;

            try {
               if (!pr.field.equals("new")) {
                  error = this.applyField(p, pr, text);
                  return;
               }

               error = this.createEconomy(p, text);
            } catch (Exception ex) {
               this.plugin.getLogger().log(Level.SEVERE, "Erro ao aplicar a edição do menu", ex);
               error = "Erro interno. Veja o console.";
               return;
            } finally {
               if (error != null) {
                  p.sendMessage(color("&c" + error));
                  if (id != null) {
                     this.later(p, -1, id);
                  } else {
                     this.later(p, 0, (String)null);
                  }
               }

            }

         } else {
            p.sendMessage(color("&7Cancelado."));
            this.later(p, 0, pr.currency);
         }
      }
   }

   private String applyField(Player p, Prompt pr, String text) {
      String id = pr.currency;
      switch (pr.field) {
         case "singular":
         case "plural":
            if (!text.isEmpty() && text.length() <= 32) {
               return this.save(p, id, "name." + pr.field, YmlEdit.quote(text)) ? null : "Não foi possível salvar.";
            }

            return "O nome deve ter de 1 a 32 caracteres.";
         case "default":
            double v = Amounts.parse(text);
            if (!Double.isNaN(v) && !(v < (double)0.0F) && !Double.isInfinite(v)) {
               return this.save(p, id, "default", plain(v)) ? null : "Não foi possível salvar.";
            }

            return "Quantia inválida. Exemplos: 0, 1000, 2.5k.";
         case "minpay":
            double minPay = Amounts.parse(text);
            if (!Double.isNaN(minPay) && !(minPay < (double)0.0F) && !Double.isInfinite(minPay)) {
               return this.save(p, id, "pay.min", plain(minPay)) ? null : "Não foi possível salvar.";
            }

            return "Quantia inválida. Exemplos: 1, 500, 1k.";
         case "delay":
            Integer n = parseInt(text, 0, 3600);
            if (n == null) {
               return "Digite um número inteiro de 0 a 3600.";
            }

            return this.save(p, id, "command-delay", String.valueOf(n)) ? null : "Não foi possível salvar.";
         case "top":
            Integer topSize = parseInt(text, 1, 50);
            if (topSize == null) {
               return "Digite um número inteiro de 1 a 50.";
            }

            return this.save(p, id, "top.size", String.valueOf(topSize)) ? null : "Não foi possível salvar.";
         case "command":
            String name = text.toLowerCase(Locale.ROOT);
            if (name.startsWith("/")) {
               name = name.substring(1);
            }

            if (!name.matches("[a-z0-9_-]{1,32}")) {
               return "Comando inválido: use letras minúsculas, números, - e _ (até 32).";
            } else {
               if (this.plugin.getCurrencies().commandNameTaken(name, id)) {
                  return "Já existe um comando chamado /" + name + ".";
               }

               return this.save(p, id, "command.name", YmlEdit.quote(name)) ? null : "Não foi possível salvar.";
            }
         case "aliases":
            List<String> aliases = new ArrayList();
            if (!text.equalsIgnoreCase("nenhum") && !text.equalsIgnoreCase("none")) {
               for(String part : text.toLowerCase(Locale.ROOT).split("[,\\s]+")) {
                  String a = part.startsWith("/") ? part.substring(1) : part;
                  if (!a.isEmpty()) {
                     if (!a.matches("[a-z0-9_-]{1,32}")) {
                        return "Apelido inválido: '" + a + "'.";
                     }

                     if (this.plugin.getCurrencies().commandNameTaken(a, id)) {
                        return "Já existe um comando chamado /" + a + ".";
                     }

                     if (!aliases.contains(a)) {
                        aliases.add(a);
                     }
                  }
               }
            }

            if (aliases.size() > 8) {
               return "No máximo 8 apelidos.";
            } else {
               return this.save(p, id, "command.aliases", YmlEdit.list(aliases)) ? null : "Não foi possível salvar.";
            }
         default:
            return "Campo desconhecido.";
      }
   }

   private boolean save(Player p, String id, String path, String value) {
      File f = new File(this.plugin.getDataFolder(), "economies/" + id + ".yml");
      byte[] before = null;

      try {
         before = Files.readAllBytes(f.toPath());
         Files.write((new File(f.getPath() + ".bak")).toPath(), before, new OpenOption[0]);
         Map<String, String> change = new LinkedHashMap();
         change.put(path, value);
         YmlEdit.apply(f, change);
         new Currency(id, Yml.load(f));
      } catch (Exception ex) {
         this.restore(f, before);
         this.plugin.getLogger().log(Level.WARNING, "Edição de " + id + "." + path + " desfeita: " + ex.getMessage());
         p.sendMessage(color("&cNão foi possível salvar (alteração desfeita): " + ex.getMessage()));
         this.later(p, -1, id);
         return false;
      }

      this.plugin.getCurrencies().reload();
      this.later(p, -1, id);
      return true;
   }

   private void restore(File f, byte[] before) {
      if (before != null) {
         try {
            Files.write(f.toPath(), before, new OpenOption[0]);
         } catch (IOException e) {
            this.plugin.getLogger().log(Level.SEVERE, "Não foi possível restaurar " + f.getName(), e);
         }

      }
   }

   private void setVault(Player p, String id) {
      File f = new File(this.plugin.getDataFolder(), "config.yml");

      try {
         Map<String, String> change = new LinkedHashMap();
         change.put("vault-currency", YmlEdit.quote(id));
         YmlEdit.apply(f, change);
         this.plugin.reloadConfig();
      } catch (Exception ex) {
         p.sendMessage(color("&cNão foi possível salvar o config.yml: " + ex.getMessage()));
         return;
      }

      p.sendMessage(color("&aA economia do Vault agora é &f" + id + "&a. &7Reinicie o servidor para aplicar."));
      this.later(p, -1, id);
   }

   private String createEconomy(Player p, String raw) {
      String id = raw.toLowerCase(Locale.ROOT);
      if (!id.matches("[a-z0-9_]{1,24}")) {
         return "Nome inválido: use letras minúsculas, números e _ (até 24).";
      } else if (this.plugin.getCurrencies().get(id) != null) {
         return "Já existe uma economia chamada " + id + ".";
      } else if (this.plugin.getCurrencies().commandNameTaken(id, id)) {
         return "Já existe um comando chamado /" + id + "; escolha outro nome.";
      } else {
         File dir = new File(this.plugin.getDataFolder(), "economies");
         File f = new File(dir, id + ".yml");
         if (f.exists()) {
            return "O arquivo economies/" + id + ".yml já existe.";
         } else {
            try {
               String template = this.readTemplate();
               template = template.replace("coins", id).replace("COINS", id.toUpperCase(Locale.ROOT));
               if (!dir.isDirectory() && !dir.mkdirs()) {
                  return "Não foi possível criar a pasta economies/.";
               }

               Files.write(f.toPath(), template.getBytes(StandardCharsets.UTF_8), new OpenOption[0]);
               Map<String, String> change = new LinkedHashMap();
               change.put("name.singular", YmlEdit.quote(id));
               change.put("name.plural", YmlEdit.quote(id));
               change.put("command.name", YmlEdit.quote(id));
               change.put("command.aliases", "[]");
               change.put("default", "0");
               YmlEdit.apply(f, change);
               new Currency(id, Yml.load(f));
            } catch (Exception ex) {
               if (f.exists() && !f.delete()) {
                  this.plugin.getLogger().warning("Não foi possível apagar " + f.getName() + " após falha.");
               }

               this.plugin.getLogger().log(Level.WARNING, "Falha ao criar a economia " + id, ex);
               return "Não foi possível criar a economia: " + ex.getMessage();
            }

            this.plugin.getCurrencies().reload();
            p.sendMessage(color("&aEconomia &f" + id + " &acriada. Configure-a abaixo."));
            this.later(p, -1, id);
            return null;
         }
      }
   }

   private String readTemplate() throws IOException {
      InputStream in = this.plugin.getResource("economies/coins.yml");
      if (in == null) {
         throw new IOException("modelo economies/coins.yml ausente no plugin");
      } else {
         String var5;
         try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];

            int n;
            while((n = in.read(buf)) > 0) {
               out.write(buf, 0, n);
            }

            var5 = new String(out.toByteArray(), StandardCharsets.UTF_8);
         } finally {
            in.close();
         }

         return var5;
      }
   }

   private void later(final Player p, final int page, final String editId) {
      Bukkit.getScheduler().runTask(this.plugin.getLoader(), new Runnable() {
         public void run() {
            if (p.isOnline() && MenuManager.canUse(p)) {
               if (editId != null) {
                  MenuManager.this.openEdit(p, editId);
               } else {
                  MenuManager.this.openMain(p, page);
               }

            }
         }
      });
   }

   private static boolean canUse(Player p) {
      return p.hasPermission("coreeconomias.menu") || p.hasPermission("coreeconomias.admin");
   }

   private ItemStack headItem(String key, Material fallback, String name, String... lore) {
      String texture = this.plugin.getConfig().getString("menu-heads." + key, key.equals("name") ? "http://textures.minecraft.net/texture/1a2e6edb31749ac09547a2fb930ecbedb14d14cd78996c9fb51ab7d399c734ee" : "");
      boolean configured = texture != null && !texture.trim().isEmpty();
      ItemStack it = configured ? Heads.fromTexture(texture) : null;
      if (it == null) {
         if (configured && this.warnedHeads.putIfAbsent(key, Boolean.TRUE) == null) {
            this.plugin.getLogger().warning("menu-heads." + key + " inválido ou sem suporte nesta versão; usando o item padrão.");
         }

         return item(fallback, name, lore);
      } else {
         ItemMeta meta = it.getItemMeta();
         if (meta != null) {
            meta.setDisplayName(color(name));
            List<String> lines = new ArrayList();

            for(String l : lore) {
               lines.add(color(l));
            }

            meta.setLore(lines);
            it.setItemMeta(meta);
         }

         return it;
      }
   }

   private ItemStack toggle(String name, boolean on, String description) {
      return this.headItem(on ? "toggle-on" : "toggle-off", on ? Material.EMERALD : Material.REDSTONE, name, " &8• &7Estado: " + (on ? "&a&lLIGADO" : "&c&lDESLIGADO"), description, "", "&e» Clique para alternar");
   }

   private static ItemStack item(Material material, String name, String... lore) {
      ItemStack it = new ItemStack(material);
      ItemMeta meta = it.getItemMeta();
      if (meta != null) {
         meta.setDisplayName(color(name));
         List<String> lines = new ArrayList();

         for(String l : lore) {
            lines.add(color(l));
         }

         meta.setLore(lines);
         it.setItemMeta(meta);
      }

      return it;
   }

   private static String color(String s) {
      return ChatColor.translateAlternateColorCodes('&', s);
   }

   private static String join(List list) {
      StringBuilder sb = new StringBuilder();

      for(int i = 0; i < list.size(); ++i) {
         if (i > 0) {
            sb.append(", ");
         }

         sb.append((String)list.get(i));
      }

      return sb.toString();
   }

   private static Integer parseInt(String s, int min, int max) {
      try {
         int n = Integer.parseInt(s.trim());
         return n >= min && n <= max ? n : null;
      } catch (NumberFormatException var4) {
         return null;
      }
   }

   private static String plain(double v) {
      String s = BigDecimal.valueOf(v).stripTrailingZeros().toPlainString();
      return s.equals("") ? "0" : s;
   }

   private static enum Kind {
      MAIN,
      EDIT;

      // $FF: synthetic method
      private static Kind[] $values() {
         return new Kind[]{MAIN, EDIT};
      }
   }

   private static final class Holder implements InventoryHolder {
      final Kind kind;
      final String currency;
      final int page;
      Inventory inventory;

      Holder(Kind kind, String currency, int page) {
         this.kind = kind;
         this.currency = currency;
         this.page = page;
      }

      public Inventory getInventory() {
         return this.inventory;
      }
   }

   private static final class Prompt {
      final String field;
      final String currency;
      final long expires;

      Prompt(String field, String currency) {
         this.field = field;
         this.currency = currency;
         this.expires = System.currentTimeMillis() + 60000L;
      }
   }
}
