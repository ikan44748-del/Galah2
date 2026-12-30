package my.kampung.galah;

import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scoreboard.Scoreboard;

import java.util.UUID;

/** Per-player match state plus a backup of what they had before joining. */
public final class PlayerData {
    public final UUID id;
    public Team team;
    public boolean out;          // tagged this round
    public boolean returning;    // PULANG
    public int guard;            // 0 = not guarding, 1 = Kepala, 2..4 = line number
    public int progress;         // most lines crossed on the current leg
    public Scoreboard board;

    private final ItemStack[] items;
    private final Location location;
    private final GameMode mode;
    private final Scoreboard oldBoard;
    private final int food;
    private final double health;

    public PlayerData(Player p) {
        id = p.getUniqueId();
        items = p.getInventory().getContents().clone();
        location = p.getLocation();
        mode = p.getGameMode();
        oldBoard = p.getScoreboard();
        food = p.getFoodLevel();
        health = p.getHealth();
    }

    public void restore(Player p) {
        p.getInventory().setContents(items);
        p.setGameMode(mode);
        p.setScoreboard(oldBoard);
        p.setFoodLevel(food);
        p.setHealth(health);
        p.teleport(location);
    }
}
