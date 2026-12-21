package dev.unstablesmp;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.inventory.EquipmentSlot;

import java.util.UUID;

public final class Listeners implements Listener {
    private final UnstablePlugin plugin;

    public Listeners(UnstablePlugin plugin) {
        this.plugin = plugin;
    }

    /** Right-click an NPC: recruiters pick a side, contacts hand out missions. */
    @EventHandler
    public void onInteract(PlayerInteractEntityEvent e) {
        if (e.getHand() != EquipmentSlot.HAND) return;
        String key = plugin.bots().npcKeyOf(e.getRightClicked());
        if (key == null) return;
        e.setCancelled(true);
        Player p = e.getPlayer();
        switch (key) {
            case "recruiter_law" -> plugin.zones().pick(p, Role.LAW);
            case "recruiter_bandit" -> plugin.zones().pick(p, Role.BANDIT);
            case "giver_law", "giver_bandit" -> {
                Role role = plugin.store().role(p.getUniqueId());
                if (!key.equals("giver_" + role.key())) {
                    UnstablePlugin.msg(p, "That's not your team's contact.");
                    return;
                }
                plugin.missions().begin(p, false);
            }
            default -> { }
        }
    }

    /** Mission enemies drop nothing and count toward the mission. */
    @EventHandler
    public void onEntityDeath(EntityDeathEvent e) {
        String owner = plugin.bots().enemyOwner(e.getEntity());
        if (owner == null) return;
        e.getDrops().clear();
        e.setDroppedExp(0);
        plugin.missions().enemyKilled(UUID.fromString(owner), e.getEntity().getUniqueId().toString());
    }

    @EventHandler
    public void onPlayerDeath(PlayerDeathEvent e) {
        Player p = e.getPlayer();
        plugin.missions().botPlayerDied(p.getName());
        Role role = plugin.store().role(p.getUniqueId());
        if (role == Role.NONE) return;
        e.getDrops().clear();
        e.setDroppedExp(0);
        plugin.missions().fail(p);
    }

    /** Back to base with the kit again. */
    @EventHandler
    public void onRespawn(PlayerRespawnEvent e) {
        Player p = e.getPlayer();
        Role role = plugin.store().role(p.getUniqueId());
        if (role == Role.NONE) return;
        Location base = plugin.locs().get("base_" + role.key());
        if (base != null) e.setRespawnLocation(base);
        Bukkit.getScheduler().runTaskLater(plugin, () -> plugin.kits().give(p, role), 2L);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        UUID id = e.getPlayer().getUniqueId();
        plugin.missions().cancel(id);
        plugin.zones().forget(id);
    }
}
