package my.kampung.galah;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;
import org.bukkit.scoreboard.Criteria;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Team;

import java.util.List;
import java.util.Set;
import java.util.UUID;

public final class Board {
    private Board() {}

    public static void show(Player p, PlayerData d, Set<UUID> everyone, List<String> lines) {
        if (d.board == null) {
            d.board = Bukkit.getScoreboardManager().getNewScoreboard();
            Objective o = d.board.registerNewObjective("galah", Criteria.DUMMY, Text.c("&6&lGALAH PANJANG"));
            o.setDisplaySlot(DisplaySlot.SIDEBAR);
            // Collision off so attackers can slip past guards
            d.board.registerNewTeam("nocollide")
                    .setOption(Team.Option.COLLISION_RULE, Team.OptionStatus.NEVER);
            for (int i = 0; i < 8; i++) d.board.registerNewTeam("line" + i).addEntry(entry(i));
            p.setScoreboard(d.board);
        }
        for (UUID id : everyone) {
            Player other = Bukkit.getPlayer(id);
            if (other != null) d.board.getTeam("nocollide").addEntry(other.getName());
        }
        Objective o = d.board.getObjective("galah");
        for (int i = 0; i < 8; i++) {
            if (i < lines.size()) {
                d.board.getTeam("line" + i).setPrefix(Text.c(lines.get(i)));
                o.getScore(entry(i)).setScore(8 - i);
            } else {
                d.board.resetScores(entry(i));
            }
        }
    }

    private static String entry(int i) { return ChatColor.values()[i].toString(); }
}
