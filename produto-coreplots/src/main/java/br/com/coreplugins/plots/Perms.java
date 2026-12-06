package br.com.coreplugins.plots;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.bukkit.Bukkit;
import org.bukkit.permissions.Permission;
import org.bukkit.permissions.PermissionDefault;
import org.bukkit.plugin.PluginManager;
import org.yaml.snakeyaml.Yaml;

/**
 * Garante que todas as permissões do plugin.yml existam no Bukkit (com filhos e padrão), mesmo que o loader não
 * as registre. É isso que faz os nós aparecerem no LuckPerms (tab/editor) e que aplica os padrões (true/op).
 * A fonte única é o próprio plugin.yml: para criar uma permissão nova basta declará-la lá.
 */
public final class Perms {
    private final CorePlots pl;
    private final List<Permission> added = new ArrayList<Permission>();
    private final List<String> nodes = new ArrayList<String>();

    Perms(CorePlots pl) { this.pl = pl; }

    /** Todos os nós declarados, na ordem do plugin.yml. */
    public List<String> nodes() { return nodes; }

    @SuppressWarnings("unchecked")
    void register() {
        nodes.clear();
        try (InputStream in = pl.getResource("plugin.yml")) {
            if (in == null) {
                pl.getLogger().warning("plugin.yml não encontrado no jar: permissões não registradas.");
                return;
            }
            Object root = new Yaml().load(new InputStreamReader(in, StandardCharsets.UTF_8));
            if (!(root instanceof Map)) return;
            Object ps = ((Map<String, Object>) root).get("permissions");
            if (!(ps instanceof Map)) return;
            PluginManager pm = Bukkit.getPluginManager();
            for (Map.Entry<String, Object> e : ((Map<String, Object>) ps).entrySet()) {
                String node = e.getKey();
                Map<String, Object> c = e.getValue() instanceof Map ? (Map<String, Object>) e.getValue() : new LinkedHashMap<String, Object>();
                nodes.add(node);
                PermissionDefault def = PermissionDefault.getByName(String.valueOf(c.containsKey("default") ? c.get("default") : "op"));
                if (def == null) def = PermissionDefault.OP;
                Map<String, Boolean> children = new LinkedHashMap<String, Boolean>();
                Object ch = c.get("children");
                if (ch instanceof Map) {
                    for (Map.Entry<String, Object> k : ((Map<String, Object>) ch).entrySet()) {
                        children.put(k.getKey(), !Boolean.FALSE.equals(k.getValue()));
                    }
                }
                String desc = c.get("description") == null ? "" : String.valueOf(c.get("description"));
                Permission p = pm.getPermission(node);
                if (p == null) {
                    p = new Permission(node, desc, def, children);
                    pm.addPermission(p);
                    added.add(p);
                } else {
                    p.setDefault(def);
                    p.getChildren().putAll(children);
                    p.recalculatePermissibles();
                }
            }
        } catch (Throwable t) {
            pl.getLogger().warning("Falha ao registrar as permissões: " + t);
        }
    }

    void unregister() {
        PluginManager pm = Bukkit.getPluginManager();
        for (Permission p : added) pm.removePermission(p);
        added.clear();
    }
}
