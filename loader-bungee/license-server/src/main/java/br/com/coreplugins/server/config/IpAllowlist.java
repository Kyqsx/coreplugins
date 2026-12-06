package br.com.coreplugins.server.config;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Lista de IPs/redes permitidas, no formato "203.0.113.7, 198.51.100.0/24, 2001:db8::/32". Só IP literal (nada de DNS).
 * Lista vazia = desligada ({@link #isEmpty()}). Entrada inválida derruba a subida de propósito: um erro de digitação
 * não pode virar "ninguém entra" nem "todo mundo entra" sem ninguém perceber.
 */
public final class IpAllowlist {

    private static final Pattern LITERAL = Pattern.compile("^[0-9a-fA-F:.]+$");

    private record Net(byte[] address, int prefix) {
    }

    private final List<Net> nets = new ArrayList<>();

    public IpAllowlist(String csv) {
        if (csv == null || csv.isBlank()) {
            return;
        }
        for (String raw : csv.split(",")) {
            String entry = raw.trim();
            if (entry.isEmpty()) {
                continue;
            }
            nets.add(parse(entry));
        }
    }

    public boolean isEmpty() {
        return nets.isEmpty();
    }

    /** true se o IP (literal) está em alguma entrada. IP inválido: false. */
    public boolean matches(String ip) {
        byte[] a = toBytes(ip);
        if (a == null) {
            return false;
        }
        for (Net n : nets) {
            if (n.address().length == a.length && sameBits(n.address(), a, n.prefix())) {
                return true;
            }
        }
        return false;
    }

    private static Net parse(String entry) {
        String ipPart = entry;
        Integer prefix = null;
        int slash = entry.indexOf('/');
        if (slash >= 0) {
            ipPart = entry.substring(0, slash);
            try {
                prefix = Integer.parseInt(entry.substring(slash + 1));
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("license.admin-allowed-ips: entrada inválida '" + entry + "'");
            }
        }
        byte[] a = toBytes(ipPart);
        if (a == null) {
            throw new IllegalArgumentException("license.admin-allowed-ips: entrada inválida '" + entry + "'");
        }
        int max = a.length * 8;
        if (prefix == null) {
            prefix = max;
        }
        if (prefix < 0 || prefix > max) {
            throw new IllegalArgumentException("license.admin-allowed-ips: prefixo inválido em '" + entry + "'");
        }
        return new Net(a, prefix);
    }

    /** "::ffff:1.2.3.4" já vem como IPv4 do InetAddress. */
    private static byte[] toBytes(String ip) {
        if (ip == null || !LITERAL.matcher(ip).matches()) {
            return null;
        }
        try {
            return InetAddress.getByName(ip).getAddress();
        } catch (UnknownHostException e) {
            return null;
        }
    }

    private static boolean sameBits(byte[] net, byte[] ip, int prefix) {
        int full = prefix / 8;
        for (int i = 0; i < full; i++) {
            if (net[i] != ip[i]) {
                return false;
            }
        }
        int rest = prefix % 8;
        if (rest == 0) {
            return true;
        }
        int mask = (0xFF << (8 - rest)) & 0xFF;
        return (net[full] & mask) == (ip[full] & mask);
    }
}
