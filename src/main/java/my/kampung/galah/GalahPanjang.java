package my.kampung.galah;

import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

public final class GalahPanjang extends JavaPlugin {
    private GameManager game;
    private CourtBuilder builder;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        game = new GameManager(this);
        builder = new CourtBuilder(this);
        GalahCommand command = new GalahCommand(this);
        PluginCommand pc = getCommand("galah");
        pc.setExecutor(command);
        pc.setTabCompleter(command);
        getServer().getPluginManager().registerEvents(new GameListener(this), this);
        getServer().getScheduler().runTaskTimer(this, game::tick, 1L, 1L);
    }

    @Override
    public void onDisable() {
        if (game != null) game.shutdown();
    }

    public GameManager game() { return game; }
    public CourtBuilder builder() { return builder; }
}
