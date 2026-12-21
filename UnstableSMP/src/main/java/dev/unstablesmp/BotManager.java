package dev.unstablesmp;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataType;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Spawns and removes NPCs and mission enemies.
 * ENTITY mode uses vanilla entities. VEXBOT mode runs configurable console commands.
 */
public final class BotManager {
    private final UnstablePlugin plugin;
    private final NamespacedKey npcKey;
    private final NamespacedKey enemyKey;
    /** npc key -> entity UUID (ENTITY mode) or bot name (VEXBOT mode) */
    private final Map<String, String> npcs = new HashMap<>();

    public BotManager(UnstablePlugin plugin) {
        this.plugin = plugin;
        this.npcKey = new NamespacedKey(plugin, "npc");
        this.enemyKey = new NamespacedKey(plugin, "enemy_owner");
    }

    private boolean vexbot() {
        return "VEXBOT".equalsIgnoreCase(plugin.getConfig().getString("bots.mode", "ENTITY"));
    }

    private void run(String path, String name, Location l) {
        String cmd = plugin.getConfig().getString(path, "");
        if (cmd.isBlank()) return;
        cmd = cmd.replace("{name}", name)
                .replace("{world}", l == null ? "" : l.getWorld().getName())
                .replace("{x}", l == null ? "0" : String.valueOf(l.getBlockX()))
                .replace("{y}", l == null ? "0" : String.valueOf(l.getBlockY()))
                .replace("{z}", l == null ? "0" : String.valueOf(l.getBlockZ()));
        Bukkit.dispatchCommand(Bukkit.getConsoleSender(), cmd);
    }

    private static EntityType type(String s, EntityType def) {
        try {
            return EntityType.valueOf(s.toUpperCase());
        } catch (IllegalArgumentException e) {
            return def;
        }
    }

    // ---------- NPCs (belle, recruiters, mission givers) ----------

    public void spawnNpc(String key, String name, Location loc) {
        removeNpc(key, false);
        if (vexbot()) {
            run("bots.vexbot.spawn", name, loc);
            npcs.put(key, name);
            return;
        }
        EntityType t = type(plugin.getConfig().getString("bots.npc-entity", "VILLAGER"), EntityType.VILLAGER);
        Entity e = loc.getWorld().spawnEntity(loc, t);
        if (e instanceof LivingEntity le) {
            le.setAI(false);
            le.setInvulnerable(true);
            le.setSilent(true);
            le.setCollidable(false);
            le.setRemoveWhenFarAway(false);
        }
        e.customName(Component.text(name));
        e.setCustomNameVisible(true);
        e.setPersistent(false);
        e.getPersistentDataContainer().set(npcKey, PersistentDataType.STRING, key);
        npcs.put(key, e.getUniqueId().toString());
    }

    public void removeNpc(String key, boolean poof) {
        String id = npcs.remove(key);
        if (id == null) return;
        if (vexbot()) {
            run("bots.vexbot.remove", id, null);
            return;
        }
        Entity e = Bukkit.getEntity(UUID.fromString(id));
        if (e != null) {
            if (poof) e.getWorld().spawnParticle(Particle.POOF, e.getLocation().add(0, 1, 0), 15, 0.3, 0.5, 0.3, 0.02);
            e.remove();
        }
    }

    public boolean alive(String key) {
        String id = npcs.get(key);
        if (id == null) return false;
        if (vexbot()) return true;
        Entity e = Bukkit.getEntity(UUID.fromString(id));
        return e != null && !e.isDead();
    }

    public String npcKeyOf(Entity e) {
        return e.getPersistentDataContainer().get(npcKey, PersistentDataType.STRING);
    }

    public void removeAll() {
        for (String k : new java.util.ArrayList<>(npcs.keySet())) removeNpc(k, false);
    }

    // ---------- Mission enemies ----------

    /** Returns an id: entity UUID string (ENTITY mode) or "bot:<name>" (VEXBOT mode). */
    public String spawnEnemy(Player target, String name, Location loc, EntityType t) {
        if (vexbot()) {
            String base = name.replace(' ', '_');
            if (base.length() > 11) base = base.substring(0, 11);
            String botName = base + "_" + Integer.toHexString(new java.util.Random().nextInt(0xFFFF));
            run("bots.vexbot.spawn", botName, loc);
            return "bot:" + botName;
        }
        Entity e = loc.getWorld().spawnEntity(loc, t);
        e.customName(Component.text(name));
        e.setCustomNameVisible(true);
        e.setPersistent(false);
        e.getPersistentDataContainer().set(enemyKey, PersistentDataType.STRING, target.getUniqueId().toString());
        if (e instanceof Mob mob) {
            mob.setTarget(target);
            mob.setRemoveWhenFarAway(true);
        }
        return e.getUniqueId().toString();
    }

    public void removeEnemy(String id) {
        if (id.startsWith("bot:")) {
            run("bots.vexbot.remove", id.substring(4), null);
            return;
        }
        Entity e = Bukkit.getEntity(UUID.fromString(id));
        if (e != null) e.remove();
    }

    public String enemyOwner(Entity e) {
        return e.getPersistentDataContainer().get(enemyKey, PersistentDataType.STRING);
    }
}
