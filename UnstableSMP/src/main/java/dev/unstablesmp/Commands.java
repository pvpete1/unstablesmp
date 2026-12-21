package dev.unstablesmp;

import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;

public final class Commands implements CommandExecutor, TabCompleter {
    private static final List<String> LOCATION_NAMES = List.of(
            "belle", "choose", "recruiter_law", "recruiter_bandit",
            "giver_law", "giver_bandit", "base_law", "base_bandit");

    private final UnstablePlugin plugin;

    public Commands(UnstablePlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        switch (cmd.getName().toLowerCase()) {
            case "mission" -> {
                if (!(sender instanceof Player p)) return true;
                String sub = args.length > 0 ? args[0].toLowerCase() : "";
                switch (sub) {
                    case "status" -> plugin.missions().status(p);
                    case "abandon" -> plugin.missions().abandon(p);
                    default -> plugin.missions().begin(p, true);
                }
            }
            case "unstable" -> admin(sender, args);
            default -> { }
        }
        return true;
    }

    private void admin(CommandSender s, String[] a) {
        if (a.length == 0) {
            s.sendMessage("/unstable <set <name>|reload|role <player> <law|bandit|none>|reset <player>>");
            return;
        }
        switch (a[0].toLowerCase()) {
            case "set" -> {
                if (!(s instanceof Player p)) {
                    s.sendMessage("Run this in game.");
                    return;
                }
                if (a.length < 2) {
                    s.sendMessage("Usage: /unstable set <name>  (names: " + String.join(", ", LOCATION_NAMES)
                            + ", arena.<missionId>). For the choose zone: /unstable set choose <radius>");
                    return;
                }
                plugin.locs().set(a[1], p.getLocation());
                String extra = "";
                if (a[1].equalsIgnoreCase("choose") && a.length >= 3) {
                    try {
                        double r = Double.parseDouble(a[2]);
                        if (r <= 0) throw new NumberFormatException();
                        plugin.locs().setDouble("choose.radius", r);
                        extra = " with radius " + r;
                    } catch (NumberFormatException ex) {
                        s.sendMessage("Radius must be a positive number, e.g. /unstable set choose 10");
                    }
                }
                plugin.zones().refreshStatic();
                s.sendMessage("Saved location '" + a[1] + "' at your position" + extra + ".");
            }
            case "reload" -> {
                plugin.reload();
                s.sendMessage("Reloaded.");
            }
            case "role" -> {
                Player t = a.length > 1 ? Bukkit.getPlayerExact(a[1]) : null;
                Role r = a.length > 2 ? Role.parse(a[2]) : null;
                if (t == null || r == null) {
                    s.sendMessage("Usage: /unstable role <player> <law|bandit|none>");
                    return;
                }
                plugin.missions().cancel(t.getUniqueId());
                plugin.store().setRole(t.getUniqueId(), r);
                s.sendMessage(t.getName() + " is now " + r.key() + ".");
            }
            case "reset" -> {
                Player t = a.length > 1 ? Bukkit.getPlayerExact(a[1]) : null;
                if (t == null) {
                    s.sendMessage("Usage: /unstable reset <player>");
                    return;
                }
                plugin.missions().cancel(t.getUniqueId());
                plugin.store().setRole(t.getUniqueId(), Role.NONE);
                plugin.store().setCompleted(t.getUniqueId(), 0);
                s.sendMessage(t.getName() + " was reset.");
            }
            default -> s.sendMessage("Unknown subcommand.");
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command cmd, String label, String[] args) {
        List<String> out = new ArrayList<>();
        String name = cmd.getName().toLowerCase();
        if (name.equals("mission") && args.length == 1) {
            out.addAll(List.of("status", "abandon"));
        } else if (name.equals("unstable")) {
            if (args.length == 1) {
                out.addAll(List.of("set", "reload", "role", "reset"));
            } else if (args.length == 2 && args[0].equalsIgnoreCase("set")) {
                out.addAll(LOCATION_NAMES);
                for (String id : plugin.missions().allIds()) out.add("arena." + id);
            } else if (args.length == 2) {
                for (Player p : Bukkit.getOnlinePlayers()) out.add(p.getName());
            } else if (args.length == 3 && args[0].equalsIgnoreCase("role")) {
                out.addAll(List.of("law", "bandit", "none"));
            }
        }
        String last = args.length == 0 ? "" : args[args.length - 1].toLowerCase();
        out.removeIf(x -> !x.toLowerCase().startsWith(last));
        return out;
    }
}
