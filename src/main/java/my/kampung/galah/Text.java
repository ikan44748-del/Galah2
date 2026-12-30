package my.kampung.galah;

import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

import java.util.Arrays;

public final class Text {
    private Text() {}

    public static String c(String s) { return ChatColor.translateAlternateColorCodes('&', s); }

    public static ItemStack item(Material type, String name, String... lore) {
        ItemStack stack = new ItemStack(type);
        ItemMeta meta = stack.getItemMeta();
        meta.setDisplayName(c(name));
        meta.setLore(Arrays.stream(lore).map(Text::c).toList());
        stack.setItemMeta(meta);
        return stack;
    }

    public static ItemStack tool(Plugin plugin, String id, Material type, String name, String... lore) {
        ItemStack stack = item(type, name, lore);
        ItemMeta meta = stack.getItemMeta();
        meta.getPersistentDataContainer().set(new NamespacedKey(plugin, "tool"), PersistentDataType.STRING, id);
        stack.setItemMeta(meta);
        return stack;
    }

    public static String toolId(Plugin plugin, ItemStack stack) {
        if (stack == null || !stack.hasItemMeta()) return null;
        return stack.getItemMeta().getPersistentDataContainer()
                .get(new NamespacedKey(plugin, "tool"), PersistentDataType.STRING);
    }
}
