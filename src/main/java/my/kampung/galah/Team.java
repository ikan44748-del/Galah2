package my.kampung.galah;

import org.bukkit.Material;

public enum Team {
    BIRU("&9Pasukan Biru", Material.BLUE_WOOL),
    MERAH("&cPasukan Merah", Material.RED_WOOL);

    public final String label;
    public final Material wool;

    Team(String label, Material wool) {
        this.label = label;
        this.wool = wool;
    }

    public Team other() { return this == BIRU ? MERAH : BIRU; }
}
