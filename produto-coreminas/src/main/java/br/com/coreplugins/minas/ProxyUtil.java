package br.com.coreplugins.minas;

import org.bukkit.entity.Player;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.logging.Level;

/** Envia o jogador para outro servidor pelo canal BungeeCord (o Velocity entende o mesmo canal). */
final class ProxyUtil {

    static final String CANAL = "BungeeCord";

    private ProxyUtil() {
    }

    static void conectar(MinasProduct plugin, Player jogador, String servidor) {
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            DataOutputStream out = new DataOutputStream(bytes);
            out.writeUTF("Connect");
            out.writeUTF(servidor);
            jogador.sendPluginMessage(plugin.getLoader(), CANAL, bytes.toByteArray());
        } catch (IOException e) {
            plugin.getLogger().log(Level.WARNING, "Falha ao enviar " + jogador.getName() + " para " + servidor, e);
        }
    }
}
