package br.com.coreplugins.loader.velocity;

import br.com.coreplugins.loader.LoaderCore;
import com.velocitypowered.api.command.CommandSource;
import com.velocitypowered.api.command.SimpleCommand;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;

import java.text.SimpleDateFormat;
import java.util.Collection;
import java.util.Date;
import java.util.Locale;

/** /coreplugins status | reload (alias /cpl) */
final class LoaderCommand implements SimpleCommand {

    private final LoaderCore core;

    LoaderCommand(LoaderCore core) {
        this.core = core;
    }

    @Override
    public boolean hasPermission(Invocation invocation) {
        return invocation.source().hasPermission("coreplugins.admin");
    }

    @Override
    public void execute(Invocation invocation) {
        CommandSource sender = invocation.source();
        String[] args = invocation.arguments();
        String sub = args.length == 0 ? "status" : args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "status" -> {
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
            }
            case "reload" -> {
                core.refreshAsync(false, true);
                send(sender, "§e[corePlugins] §fVerificando a licença e aplicando as versões escolhidas no site. Veja o console.");
            }
            default -> send(sender, "§e/coreplugins §7[status|reload]");
        }
    }

    private static void send(CommandSource sender, String legacy) {
        sender.sendMessage(LegacyComponentSerializer.legacySection().deserialize(legacy));
    }
}
