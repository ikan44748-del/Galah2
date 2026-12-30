package my.kampung.galah;

import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.stream.Stream;

public final class GalahCommand implements TabExecutor {
    private static final List<String> PLAYER = List.of("join", "leave", "team");
    private static final List<String> ADMIN =
            List.of("buildmap", "undomap", "setlobby", "start", "stop", "nextround", "menu");
    private final GalahPanjang plugin;

    public GalahCommand(GalahPanjang plugin) { this.plugin = plugin; }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player p)) {
            sender.sendMessage("Arahan ini untuk pemain sahaja.");
            return true;
        }
        if (args.length == 0) return false;
        String sub = args[0].toLowerCase();
        if (sub.equals("buildmap") && args.length > 1 && args[1].equalsIgnoreCase("end")) {
            run(p, "buildend");
            return true;
        }
        if (ADMIN.contains(sub)) {
            run(p, sub);
            return true;
        }
        switch (sub) {
            case "join" -> plugin.game().join(p);
            case "leave" -> plugin.game().leave(p);
            case "team" -> {
                if (plugin.game().data(p) == null) p.sendMessage(Text.c("&cTaip /galah join dahulu."));
                else if (args.length < 2) Menus.openTeam(p);
                else if (args[1].equalsIgnoreCase("biru")) plugin.game().chooseTeam(p, Team.BIRU);
                else if (args[1].equalsIgnoreCase("merah")) plugin.game().chooseTeam(p, Team.MERAH);
                else p.sendMessage(Text.c("&cGuna: /galah team <biru|merah>"));
            }
            default -> { return false; }
        }
        return true;
    }

    /** Shared by commands and the admin menu. */
    public static void admin(GalahPanjang plugin, Player p, String sub) {
        if (!p.hasPermission("galah.admin")) {
            p.sendMessage(Text.c("&cAnda tiada kebenaran."));
            return;
        }
        switch (sub) {
            case "buildmap" -> plugin.builder().build(p, "kampung");
            case "buildend" -> plugin.builder().build(p, "end");
            case "undomap" -> plugin.builder().undo(p);
            case "setlobby" -> {
                if (!plugin.getConfig().isConfigurationSection("arena")) {
                    p.sendMessage(Text.c("&cBina gelanggang dahulu."));
                    return;
                }
                plugin.getConfig().set("arena.lobby", p.getLocation());
                plugin.saveConfig();
                p.sendMessage(Text.c("&aLobi ditetapkan. (Berkuat kuasa selepas perlawanan seterusnya.)"));
            }
            case "start" -> plugin.game().start(p);
            case "stop" -> plugin.game().stop("Dihentikan oleh admin.");
            case "nextround" -> plugin.game().forceNext();
            case "menu" -> Menus.openAdmin(p);
            default -> { }
        }
    }

    private void run(Player p, String sub) { admin(plugin, p, sub); }

    @Override
    public List<String> onTabComplete(CommandSender s, Command c, String label, String[] args) {
        if (args.length == 1) {
            Stream<String> all = s.hasPermission("galah.admin")
                    ? Stream.concat(PLAYER.stream(), ADMIN.stream()) : PLAYER.stream();
            return all.filter(x -> x.startsWith(args[0].toLowerCase())).toList();
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("team")) return List.of("biru", "merah");
        if (args.length == 2 && args[0].equalsIgnoreCase("buildmap")) return List.of("end");
        return List.of();
    }
}
