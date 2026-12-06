package br.com.coreplugins.loader.bungee;

import br.com.coreplugins.loader.LoaderCore;
import java.text.SimpleDateFormat;
import java.util.Collection;
import java.util.Date;
import java.util.Locale;
import net.md_5.bungee.api.CommandSender;
import net.md_5.bungee.api.chat.TextComponent;
import net.md_5.bungee.api.connection.ProxiedPlayer;
import net.md_5.bungee.api.plugin.Command;

final class LoaderCommand extends Command {
   private final LoaderCore core;
   private final String name;

   LoaderCommand(LoaderCore core, String name, String permission, String... aliases) {
      super(name, permission, aliases);
      this.core = core;
      this.name = name;
   }

   public void execute(CommandSender sender, String[] args) {
      if (sender instanceof ProxiedPlayer) {
         ProxiedPlayer p = (ProxiedPlayer)sender;
         if (p.getServer() != null) {
            p.chat("/coreplugins" + (args.length == 0 ? "" : " " + String.join(" ", args)));
         } else {
            send(sender, "§cVocê precisa estar em um servidor para usar este comando.");
         }

      } else {
         switch (args.length == 0 ? "status" : args[0].toLowerCase(Locale.ROOT)) {
            case "status":
               send(sender, "§e[corePlugins] §fEndereço autenticado: §a" + this.core.getLastAddress());
               send(sender, "§e[corePlugins] §fStatus: §a" + this.core.getLastStatus());
               long t = this.core.getLastCheckMillis();
               send(sender, "§e[corePlugins] §fÚltima verificação: §7" + (t == 0L ? "nunca" : (new SimpleDateFormat("dd/MM HH:mm:ss")).format(new Date(t))));
               Collection<String> list = this.core.getProducts().describe();
               send(sender, "§e[corePlugins] §fProdutos (" + list.size() + "):");

               for(String s : list) {
                  send(sender, "  §7- §f" + s);
               }
               break;
            case "reload":
               this.core.refreshAsync(false, true);
               send(sender, "§e[corePlugins] §fVerificando a licença e aplicando as versões escolhidas no site. Veja o console.");
               break;
            default:
               send(sender, "§e/" + this.name + " §7[status|reload]");
         }

      }
   }

   private static void send(CommandSender sender, String legacy) {
      sender.sendMessage(TextComponent.fromLegacyText(legacy));
   }
}
