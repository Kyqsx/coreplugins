package br.com.coreplugins.loader.bungee;

import br.com.coreplugins.loader.LoaderCore;
import net.md_5.bungee.api.CommandSender;
import net.md_5.bungee.api.chat.TextComponent;
import net.md_5.bungee.api.plugin.Command;

import java.text.SimpleDateFormat;
import java.util.Collection;
import java.util.Date;
import java.util.Locale;

/** /coreplugins status | reload (alias /cpl) */
final class LoaderCommand extends Command {

    private final LoaderCore core;

    LoaderCommand(LoaderCore core) {
        super("coreplugins", "coreplugins.admin", "cpl");
        this.core = core;
    }

    @Override
    public void execute(CommandSender sender, String[] args) {
        String sub = args.length == 0 ? "status" : args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "status":
                send(sender, "§e[corePlugins] §fEndereço autenticado: §a" + core.getLastAddress());
                send(sender, "§e[corePlugins] §fStatus: §a" + core.getLastStatus());
                long t = core.getLastCheckMillis();
                send(sender, "§e[corePlugins] §fÚltima verificação: §7"
                        + (t == 0 ? "nunca" : new SimpleDateFormat("dd/MM HH:mm:ss").format(new Date(t))));
                Collection<String> list = core.getProducts().describe();
                send(sender, "§e[corePlugins] §fProdutos (" + list.size() + "):");
                for (String s : list) {
                    send(sender, "  §7- §f" + s);
                }
                break;
            case "reload":
                core.refreshAsync(false, true);
                send(sender, "§e[corePlugins] §fVerificando a licença e aplicando as versões escolhidas no site. Veja o console.");
                break;
            default:
                send(sender, "§e/coreplugins §7[status|reload]");
                break;
        }
    }

    private static void send(CommandSender sender, String legacy) {
        sender.sendMessage(TextComponent.fromLegacyText(legacy));
    }
}
