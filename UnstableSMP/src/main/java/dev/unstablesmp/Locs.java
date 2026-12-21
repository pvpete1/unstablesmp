package dev.unstablesmp;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;

/** Named locations saved in locations.yml (set in game with /unstable set). */
public final class Locs {
    private final UnstablePlugin plugin;
    private final File file;
    private YamlConfiguration yml;

    public Locs(UnstablePlugin plugin) {
        this.plugin = plugin;
        plugin.getDataFolder().mkdirs();
        this.file = new File(plugin.getDataFolder(), "locations.yml");
        load();
    }

    public void load() {
        yml = YamlConfiguration.loadConfiguration(file);
    }

    public Location get(String name) {
        ConfigurationSection s = yml.getConfigurationSection(name);
        if (s == null) return null;
        World w = Bukkit.getWorld(s.getString("world", "world"));
        if (w == null) return null;
        return new Location(w, s.getDouble("x"), s.getDouble("y"), s.getDouble("z"),
                (float) s.getDouble("yaw"), (float) s.getDouble("pitch"));
    }

    public double getDouble(String path, double def) {
        return yml.getDouble(path, def);
    }

    public void setDouble(String path, double value) {
        yml.set(path, value);
        try {
            yml.save(file);
        } catch (IOException e) {
            plugin.getLogger().warning("Could not save locations.yml: " + e.getMessage());
        }
    }

    public void set(String name, Location l) {
        yml.set(name + ".world", l.getWorld().getName());
        yml.set(name + ".x", l.getX());
        yml.set(name + ".y", l.getY());
        yml.set(name + ".z", l.getZ());
        yml.set(name + ".yaw", l.getYaw());
        yml.set(name + ".pitch", l.getPitch());
        try {
            yml.save(file);
        } catch (IOException e) {
            plugin.getLogger().warning("Could not save locations.yml: " + e.getMessage());
        }
    }
}
