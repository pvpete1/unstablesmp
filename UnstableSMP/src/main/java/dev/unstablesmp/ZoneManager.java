package dev.unstablesmp;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitTask;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Handles the spawn bot (Floating_Belle), the choose-a-side zone with its recruiters,
 * and the mission-giver NPCs in each base. One cheap task runs twice a second.
 */
public final class ZoneManager {
    private final UnstablePlugin plugin;
    private final Set<UUID> choosers = new HashSet<>();
    private final Map<UUID, Long> belleCooldown = new HashMap<>();
    private boolean belleOn = false;
    private boolean recruitersOn = false;
    private int ticks = 0;
    private BukkitTask task;

    public ZoneManager(UnstablePlugin plugin) {
        this.plugin = plugin;
    }

    public void startTicking() {
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 20L, 10L);
    }

    public void shutdown() {
        if (task != null) task.cancel();
    }

    public void forget(UUID id) {
        choosers.remove(id);
        belleCooldown.remove(id);
    }

    private static boolean near(Location a, Location b, double r) {
        return a.getWorld() == b.getWorld() && a.distanceSquared(b) <= r * r;
    }

    private String npcName(String key) {
        return plugin.getConfig().getString("npcs." + key.replace('_', '-') + ".name", key);
    }

    // ---------- main tick ----------

    private void tick() {
        FileConfiguration c = plugin.getConfig();
        Location belle = plugin.locs().get("belle");
        Location choose = plugin.locs().get("choose");
        double belleR = c.getDouble("npcs.belle.trigger-radius", 6);
        double chooseR = plugin.locs().getDouble("choose.radius", c.getDouble("choose-zone-radius", 8));
        long now = System.currentTimeMillis();

        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p.getGameMode() == GameMode.SPECTATOR) continue;
            Location pl = p.getLocation();
            UUID id = p.getUniqueId();

            if (belle != null && near(pl, belle, belleR) && now >= belleCooldown.getOrDefault(id, 0L)) {
                belleCooldown.put(id, now + c.getLong("npcs.belle.cooldown-seconds", 60) * 1000L);
                greetBelle(p, belle);
            }

            if (choose != null && plugin.store().role(id) == Role.NONE) {
                if (near(pl, choose, chooseR)) {
                    if (choosers.add(id)) recruitersGreet(p);
                } else {
                    choosers.remove(id);
                }
            } else {
                choosers.remove(id);
            }
        }
        updateRecruiters();
        if (++ticks % 50 == 0) ensureGivers();
    }

    // ---------- chat helper ----------

    private void say(Player p, String name, List<String> lines, long delay, long start, Runnable after) {
        long t = start;
        for (String line : lines) {
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (p.isOnline()) p.sendMessage(Component.text("<" + name + "> " + line));
            }, t);
            t += delay;
        }
        if (after != null) {
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (p.isOnline()) after.run();
            }, t);
        }
    }

    // ---------- Floating_Belle ----------

    private void greetBelle(Player p, Location loc) {
        FileConfiguration c = plugin.getConfig();
        if (!belleOn) {
            belleOn = true;
            plugin.bots().spawnNpc("belle", npcName("belle"), loc);
            long stay = c.getLong("npcs.belle.stay-seconds", 15) * 20L;
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                plugin.bots().removeNpc("belle", true);
                belleOn = false;
            }, stay);
        }
        long delay = c.getLong("npcs.belle.line-delay-ticks", 50);
        say(p, npcName("belle"), c.getStringList("npcs.belle.lines"), delay, 0, () -> {
            int n = c.getInt("npcs.belle.chicken", 10);
            ItemStack food = new ItemStack(Material.COOKED_CHICKEN, n);
            p.getInventory().addItem(food).values()
                    .forEach(left -> p.getWorld().dropItem(p.getLocation(), left));
        });
    }

    // ---------- Recruiters / choose a side ----------

    private void recruitersGreet(Player p) {
        FileConfiguration c = plugin.getConfig();
        List<String> law = c.getStringList("npcs.recruiter-law.lines");
        List<String> bandit = c.getStringList("npcs.recruiter-bandit.lines");
        long dl = c.getLong("npcs.recruiter-law.line-delay-ticks", 50);
        long db = c.getLong("npcs.recruiter-bandit.line-delay-ticks", 50);
        say(p, npcName("recruiter_law"), law, dl, 0, null);
        say(p, npcName("recruiter_bandit"), bandit, db, law.size() * dl, () ->
                UnstablePlugin.msg(p, "Right-click a recruiter to choose your side."));
    }

    private void updateRecruiters() {
        boolean want = !choosers.isEmpty();
        if (want && !recruitersOn) {
            recruitersOn = true;
            Location l = plugin.locs().get("recruiter_law");
            Location b = plugin.locs().get("recruiter_bandit");
            if (l != null) plugin.bots().spawnNpc("recruiter_law", npcName("recruiter_law"), l);
            if (b != null) plugin.bots().spawnNpc("recruiter_bandit", npcName("recruiter_bandit"), b);
        } else if (!want && recruitersOn) {
            recruitersOn = false;
            plugin.bots().removeNpc("recruiter_law", true);
            plugin.bots().removeNpc("recruiter_bandit", true);
        }
    }

    public void pick(Player p, Role role) {
        UUID id = p.getUniqueId();
        if (role == Role.NONE) return;
        if (plugin.store().role(id) != Role.NONE) {
            UnstablePlugin.msg(p, "You already picked a side.");
            return;
        }
        plugin.store().setRole(id, role);
        choosers.remove(id);
        plugin.kits().give(p, role);
        Location base = plugin.locs().get("base_" + role.key());
        if (base != null) p.teleport(base);
        UnstablePlugin.msg(p, "You joined the " + (role == Role.LAW ? "law" : "bandits")
                + ". Find your contact in the base and use /mission.");
        updateRecruiters();
    }

    // ---------- Mission givers (static NPCs) ----------

    public void ensureGivers() {
        for (Role r : new Role[]{Role.LAW, Role.BANDIT}) {
            String key = "giver_" + r.key();
            Location l = plugin.locs().get(key);
            if (l == null || plugin.bots().alive(key)) continue;
            if (!l.getWorld().isChunkLoaded(l.getBlockX() >> 4, l.getBlockZ() >> 4)) continue;
            plugin.bots().spawnNpc(key, npcName(key), l);
        }
    }

    /** Respawns everything static after a reload or a location change. */
    public void refreshStatic() {
        for (String key : new String[]{"belle", "recruiter_law", "recruiter_bandit", "giver_law", "giver_bandit"}) {
            plugin.bots().removeNpc(key, false);
        }
        belleOn = false;
        recruitersOn = false;
        ensureGivers();
    }
}
