package dev.unstablesmp;

import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

import java.util.Map;

public final class KitManager {
    private final UnstablePlugin plugin;

    public KitManager(UnstablePlugin plugin) {
        this.plugin = plugin;
    }

    /** Gives the role's kit from config. Armor goes in armor slots, the rest into the inventory. */
    public void give(Player p, Role role) {
        if (role == Role.NONE) return;
        PlayerInventory inv = p.getInventory();
        for (Map<?, ?> m : plugin.getConfig().getMapList("kits." + role.key())) {
            Material mat = Material.matchMaterial(String.valueOf(m.get("item")));
            if (mat == null) continue;
            Object amt = m.get("amount");
            ItemStack it = new ItemStack(mat, amt instanceof Number num ? num.intValue() : 1);
            if (m.get("enchants") instanceof Map<?, ?> enchants) {
                for (Map.Entry<?, ?> e : enchants.entrySet()) {
                    Enchantment ench = Registry.ENCHANTMENT.get(
                            NamespacedKey.minecraft(String.valueOf(e.getKey()).toLowerCase()));
                    if (ench != null && e.getValue() instanceof Number lvl) {
                        it.addUnsafeEnchantment(ench, lvl.intValue());
                    }
                }
            }
            String name = mat.name();
            if (name.endsWith("_HELMET")) inv.setHelmet(it);
            else if (name.endsWith("_CHESTPLATE")) inv.setChestplate(it);
            else if (name.endsWith("_LEGGINGS")) inv.setLeggings(it);
            else if (name.endsWith("_BOOTS")) inv.setBoots(it);
            else inv.addItem(it).values().forEach(left -> p.getWorld().dropItem(p.getLocation(), left));
        }
    }
}
