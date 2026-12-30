package my.kampung.galah;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

public final class Menus {
    private Menus() {}

    public enum Type { TEAM, VOTE, ADMIN }

    public static final class Holder implements InventoryHolder {
        public final Type type;
        private Inventory inventory;

        private Holder(Type type) { this.type = type; }

        @Override
        public Inventory getInventory() { return inventory; }
    }

    private static Inventory create(Type type, int size, String title) {
        Holder h = new Holder(type);
        h.inventory = Bukkit.createInventory(h, size, Text.c(title));
        return h.inventory;
    }

    public static void openTeam(Player p) {
        Inventory i = create(Type.TEAM, 9, "&8Pilih Pasukan");
        i.setItem(2, Text.item(Team.BIRU.wool, Team.BIRU.label));
        i.setItem(6, Text.item(Team.MERAH.wool, Team.MERAH.label));
        p.openInventory(i);
    }

    public static void openVote(Player p) {
        Inventory i = create(Type.VOTE, 9, "&8Undian Kapten (10 saat)");
        i.setItem(2, Text.item(Material.IRON_SWORD, "&aSERANG"));
        i.setItem(6, Text.item(Material.SHIELD, "&cJAGA"));
        p.openInventory(i);
    }

    public static void openAdmin(Player p) {
        Inventory i = create(Type.ADMIN, 27, "&8Menu Admin Galah");
        i.setItem(10, Text.item(Material.BRICKS, "&aBina Gelanggang"));
        i.setItem(11, Text.item(Material.TNT, "&cBatalkan Binaan"));
        i.setItem(12, Text.item(Material.RED_BED, "&eTetapkan Lobi"));
        i.setItem(14, Text.item(Material.LIME_DYE, "&aMula Perlawanan"));
        i.setItem(15, Text.item(Material.BARRIER, "&cHenti Perlawanan"));
        i.setItem(16, Text.item(Material.CLOCK, "&bPusingan Seterusnya"));
        i.setItem(19, Text.item(Material.END_STONE, "&dBina Gelanggang The End"));
        p.openInventory(i);
    }
}
