package dev.unstablesmp;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/**
 * Missions: take one from your contact, get teleported to the arena, finish it and
 * get teleported back. Dying fails it (you redo it). Every N completions you rank up.
 */
public final class MissionManager {
    public enum Type { KILL, DEFEND, GATHER }

    public record Mission(String id, Type type, String title, String story, String enemyName,
                          EntityType enemyType, int amount, int duration, int waveSize,
                          int waveInterval, Material material) {}

    private static final class Active {
        final Mission m;
        final UUID player;
        final Set<String> enemies = new HashSet<>();
        int kills;
        int seconds;
        long endAt;
        BukkitTask task;

        Active(Mission m, UUID player) {
            this.m = m;
            this.player = player;
        }
    }

    private final UnstablePlugin plugin;
    private final Map<Role, List<Mission>> defs = new EnumMap<>(Role.class);
    private final Map<UUID, Active> active = new HashMap<>();
    private final Random rng = new Random();

    public MissionManager(UnstablePlugin plugin) {
        this.plugin = plugin;
        load();
    }

    private static String str(Map<?, ?> m, String k, String d) {
        Object o = m.get(k);
        return o == null ? d : String.valueOf(o);
    }

    private static int num(Map<?, ?> m, String k, int d) {
        return m.get(k) instanceof Number n ? n.intValue() : d;
    }

    public void load() {
        defs.clear();
        for (Role r : new Role[]{Role.LAW, Role.BANDIT}) {
            List<Mission> list = new ArrayList<>();
            for (Map<?, ?> m : plugin.getConfig().getMapList("missions." + r.key())) {
                Type t;
                try {
                    t = Type.valueOf(str(m, "type", "KILL").toUpperCase());
                } catch (IllegalArgumentException e) {
                    t = Type.KILL;
                }
                EntityType et;
                try {
                    et = EntityType.valueOf(str(m, "enemy-type", "VINDICATOR").toUpperCase());
                } catch (IllegalArgumentException e) {
                    et = EntityType.VINDICATOR;
                }
                Material mat = Material.matchMaterial(str(m, "material", "OAK_LOG"));
                if (mat == null) mat = Material.OAK_LOG;
                list.add(new Mission(str(m, "id", r.key() + "_" + (list.size() + 1)), t,
                        str(m, "title", "Mission"), str(m, "story", ""),
                        str(m, "enemy-name", "Bandit"), et,
                        num(m, "amount", 5), num(m, "duration", 60),
                        num(m, "wave-size", 3), num(m, "wave-interval", 15), mat));
            }
            defs.put(r, list);
        }
    }

    public List<String> allIds() {
        List<String> ids = new ArrayList<>();
        for (List<Mission> l : defs.values()) for (Mission m : l) ids.add(m.id());
        return ids;
    }

    // ---------- ranks ----------

    public String rankName(Role r, int completed) {
        List<String> ranks = plugin.getConfig().getStringList("ranks." + r.key());
        if (ranks.isEmpty()) return "Member";
        int every = Math.max(1, plugin.getConfig().getInt("mission.ranks-every", 3));
        return ranks.get(Math.min(completed / every, ranks.size() - 1));
    }

    // ---------- starting ----------

    private boolean nearGiver(Player p, Role role) {
        Location g = plugin.locs().get("giver_" + role.key());
        if (g == null || g.getWorld() != p.getWorld()) return g == null;
        double r = plugin.getConfig().getDouble("mission.giver-radius", 6);
        return g.distanceSquared(p.getLocation()) <= r * r;
    }

    public void begin(Player p, boolean requireNear) {
        UUID id = p.getUniqueId();
        Role role = plugin.store().role(id);
        if (role == Role.NONE) {
            UnstablePlugin.msg(p, "Pick a side first by right-clicking a recruiter.");
            return;
        }
        if (active.containsKey(id)) {
            status(p);
            return;
        }
        if (requireNear && !nearGiver(p, role)) {
            String giver = plugin.getConfig().getString("npcs.giver-" + role.key() + ".name", "your contact");
            UnstablePlugin.msg(p, "Walk up to " + giver + " in your base to get a mission.");
            return;
        }
        List<Mission> list = defs.getOrDefault(role, List.of());
        if (list.isEmpty()) {
            UnstablePlugin.msg(p, "No missions are set up for your team yet.");
            return;
        }
        Mission m = list.get(plugin.store().completed(id) % list.size());
        Location arena = plugin.locs().get("arena." + m.id());
        if (arena == null) {
            UnstablePlugin.msg(p, "The arena for this mission isn't set yet (arena." + m.id() + "). Tell an admin.");
            return;
        }

        Active a = new Active(m, id);
        active.put(id, a);
        p.teleport(arena);
        p.showTitle(Title.title(Component.text(m.title(), NamedTextColor.GOLD),
                Component.text(rankName(role, plugin.store().completed(id)), NamedTextColor.GRAY)));
        UnstablePlugin.msg(p, m.story());

        switch (m.type()) {
            case KILL -> spawn(a, p, m.amount());
            case DEFEND -> {
                a.endAt = System.currentTimeMillis() + m.duration() * 1000L;
                spawn(a, p, m.waveSize());
                UnstablePlugin.msg(p, "Survive for " + m.duration() + " seconds.");
            }
            case GATHER -> UnstablePlugin.msg(p, "Gather " + m.amount() + " " + m.material().name().toLowerCase().replace('_', ' ') + ".");
        }
        a.task = Bukkit.getScheduler().runTaskTimer(plugin, () -> tick(a), 20L, 20L);
    }

    private void spawn(Active a, Player p, int n) {
        Location arena = plugin.locs().get("arena." + a.m.id());
        if (arena == null) return;
        double r = plugin.getConfig().getDouble("mission.arena-radius", 8);
        World w = arena.getWorld();
        for (int i = 0; i < n; i++) {
            double x = arena.getX() + (rng.nextDouble() * 2 - 1) * r;
            double z = arena.getZ() + (rng.nextDouble() * 2 - 1) * r;
            int y = w.getHighestBlockYAt((int) Math.floor(x), (int) Math.floor(z)) + 1;
            String id = plugin.bots().spawnEnemy(p, a.m.enemyName(), new Location(w, x, y, z), a.m.enemyType());
            if (id != null) a.enemies.add(id);
        }
    }

    // ---------- ticking ----------

    private void tick(Active a) {
        Player p = Bukkit.getPlayer(a.player);
        if (p == null || p.isDead()) return;
        switch (a.m.type()) {
            case DEFEND -> {
                a.seconds++;
                if (System.currentTimeMillis() >= a.endAt) {
                    complete(a);
                    return;
                }
                if (a.seconds % Math.max(1, a.m.waveInterval()) == 0) spawn(a, p, a.m.waveSize());
            }
            case GATHER -> {
                int have = 0;
                for (ItemStack it : p.getInventory().getContents()) {
                    if (it != null && it.getType() == a.m.material()) have += it.getAmount();
                }
                if (have >= a.m.amount()) {
                    p.getInventory().removeItem(new ItemStack(a.m.material(), a.m.amount()));
                    complete(a);
                }
            }
            default -> { }
        }
    }

    // ---------- kills ----------

    public void enemyKilled(UUID owner, String enemyId) {
        Active a = active.get(owner);
        if (a == null || !a.enemies.remove(enemyId)) return;
        a.kills++;
        if (a.m.type() == Type.KILL && a.kills >= a.m.amount()) complete(a);
    }

    /** VEXBOT mode: a bot is a fake player, so its death arrives as a player death. */
    public void botPlayerDied(String name) {
        for (Active a : new ArrayList<>(active.values())) {
            if (a.enemies.contains("bot:" + name)) enemyKilled(a.player, "bot:" + name);
        }
    }

    // ---------- finishing ----------

    private void cleanup(Active a) {
        if (a.task != null) a.task.cancel();
        for (String id : a.enemies) plugin.bots().removeEnemy(id);
        a.enemies.clear();
    }

    private void complete(Active a) {
        cleanup(a);
        active.remove(a.player);
        int done = plugin.store().completed(a.player) + 1;
        plugin.store().setCompleted(a.player, done);
        Player p = Bukkit.getPlayer(a.player);
        if (p == null) return;
        Role role = plugin.store().role(a.player);
        Location base = plugin.locs().get("base_" + role.key());
        if (base != null) p.teleport(base);
        UnstablePlugin.msg(p, "Mission complete: " + a.m.title() + " (" + done + " done).");
        int every = Math.max(1, plugin.getConfig().getInt("mission.ranks-every", 3));
        if (done % every == 0) {
            p.showTitle(Title.title(Component.text("Rank up!", NamedTextColor.GREEN),
                    Component.text(rankName(role, done), NamedTextColor.GOLD)));
            UnstablePlugin.msg(p, "You are now a " + rankName(role, done) + ".");
        }
    }

    /** Called when the player dies mid-mission: they have to redo it. */
    public void fail(Player p) {
        Active a = active.remove(p.getUniqueId());
        if (a == null) return;
        cleanup(a);
        UnstablePlugin.msg(p, "Mission failed. Go back to your contact and redo it.");
    }

    public void abandon(Player p) {
        Active a = active.remove(p.getUniqueId());
        if (a == null) {
            UnstablePlugin.msg(p, "You don't have an active mission.");
            return;
        }
        cleanup(a);
        Location base = plugin.locs().get("base_" + plugin.store().role(p.getUniqueId()).key());
        if (base != null) p.teleport(base);
        UnstablePlugin.msg(p, "Mission abandoned.");
    }

    /** Quiet cancel for quitting or shutdown. */
    public void cancel(UUID id) {
        Active a = active.remove(id);
        if (a != null) cleanup(a);
    }

    public void cancelAll() {
        for (UUID id : new ArrayList<>(active.keySet())) cancel(id);
    }

    public void status(Player p) {
        Active a = active.get(p.getUniqueId());
        Role role = plugin.store().role(p.getUniqueId());
        int done = plugin.store().completed(p.getUniqueId());
        if (a == null) {
            UnstablePlugin.msg(p, "No active mission. Rank: " + rankName(role, done) + " (" + done + " missions done).");
            return;
        }
        String progress = switch (a.m.type()) {
            case KILL -> a.kills + "/" + a.m.amount() + " enemies down";
            case DEFEND -> Math.max(0, (a.endAt - System.currentTimeMillis()) / 1000) + "s left";
            case GATHER -> "bring " + a.m.amount() + " " + a.m.material().name().toLowerCase().replace('_', ' ');
        };
        UnstablePlugin.msg(p, a.m.title() + ": " + progress + ".");
    }
}
