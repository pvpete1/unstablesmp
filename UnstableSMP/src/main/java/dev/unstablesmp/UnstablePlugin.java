package dev.unstablesmp;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

public final class UnstablePlugin extends JavaPlugin {
    private PlayerStore store;
    private Locs locs;
    private KitManager kits;
    private BotManager bots;
    private MissionManager missions;
    private ZoneManager zones;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        store = new PlayerStore(this);
        locs = new Locs(this);
        kits = new KitManager(this);
        bots = new BotManager(this);
        missions = new MissionManager(this);
        zones = new ZoneManager(this);

        getServer().getPluginManager().registerEvents(new Listeners(this), this);
        Commands cmds = new Commands(this);
        for (String name : new String[]{"mission", "unstable"}) {
            PluginCommand c = getCommand(name);
            if (c != null) {
                c.setExecutor(cmds);
                c.setTabCompleter(cmds);
            }
        }
        // Wait a tick so all worlds are loaded before spawning the mission givers.
        getServer().getScheduler().runTask(this, zones::refreshStatic);
        zones.startTicking();
    }

    @Override
    public void onDisable() {
        if (missions != null) missions.cancelAll();
        if (zones != null) zones.shutdown();
        if (bots != null) bots.removeAll();
        if (store != null) store.save();
    }

    public void reload() {
        reloadConfig();
        locs.load();
        missions.load();
        zones.refreshStatic();
    }

    public static void msg(Player p, String text) {
        p.sendMessage(Component.text("[Unstable] ", NamedTextColor.GOLD)
                .append(Component.text(text, NamedTextColor.WHITE)));
    }

    public PlayerStore store() { return store; }
    public Locs locs() { return locs; }
    public KitManager kits() { return kits; }
    public BotManager bots() { return bots; }
    public MissionManager missions() { return missions; }
    public ZoneManager zones() { return zones; }
}
