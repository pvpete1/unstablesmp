package dev.unstablesmp;

import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.UUID;

public final class PlayerStore {
    private final UnstablePlugin plugin;
    private final File file;
    private final YamlConfiguration yml;

    public PlayerStore(UnstablePlugin plugin) {
        this.plugin = plugin;
        plugin.getDataFolder().mkdirs();
        this.file = new File(plugin.getDataFolder(), "players.yml");
        this.yml = YamlConfiguration.loadConfiguration(file);
    }

    public Role role(UUID id) {
        Role r = Role.parse(yml.getString(id + ".role", "NONE"));
        return r == null ? Role.NONE : r;
    }

    public void setRole(UUID id, Role role) {
        if (role(id) != role) yml.set(id + ".completed", 0);
        yml.set(id + ".role", role.name());
        save();
    }

    public int completed(UUID id) {
        return yml.getInt(id + ".completed", 0);
    }

    public void setCompleted(UUID id, int n) {
        yml.set(id + ".completed", n);
        save();
    }

    public void save() {
        try {
            yml.save(file);
        } catch (IOException e) {
            plugin.getLogger().warning("Could not save players.yml: " + e.getMessage());
        }
    }
}
