package br.com.coreplugins.loader.velocity;

import br.com.coreplugins.loader.LoaderCore;
import com.velocitypowered.api.command.CommandSource;
import com.velocitypowered.api.command.SimpleCommand;
import java.text.SimpleDateFormat;
import java.util.Collection;
import java.util.Date;
import java.util.Locale;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;

final class LoaderCommand implements SimpleCommand {
   private final LoaderCore core;

   LoaderCommand(LoaderCore core) {
      this.core = core;
   }

   public boolean hasPermission(SimpleCommand.Invocation invocation) {
      return invocation.source().hasPermission("coreplugins.admin");
   }

   public void execute(SimpleCommand.Invocation invocation) {
      CommandSource sender = invocation.source();
      String[] args = (String[])invocation.arguments();
      switch (args.length == 0 ? "status" : args[0].toLowerCase(Locale.ROOT)) {
         case "status":
            send(sender, "§e[corePlugins] §fEndereço autenticado: §a" + this.core.getLastAddress());
            send(sender, "§e[corePlugins] §fStatus: §a" + this.core.getLastStatus());
            long t = this.core.getLastCheckMillis();
            String var10001 = t == 0L ? "nunca" : (new SimpleDateFormat("dd/MM HH:mm:ss")).format(new Date(t));
            send(sender, "§e[corePlugins] §fÚltima verificação: §7" + var10001);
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
            send(sender, "§e/coreplugins §7[status|reload]");
      }

   }

   private static void send(CommandSource sender, String legacy) {
      sender.sendMessage(LegacyComponentSerializer.legacySection().deserialize(legacy));
   }
}
