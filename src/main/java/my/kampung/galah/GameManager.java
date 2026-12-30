package my.kampung.galah;

import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import java.util.*;

public final class GameManager {
    public enum Phase { LOBBY, VOTE, COUNTDOWN, PLAYING, BREAK }

    private final GalahPanjang plugin;
    private final Map<UUID, PlayerData> players = new LinkedHashMap<>();
    private final Set<UUID> swept = new HashSet<>();
    private final Map<Team, Integer> score = new EnumMap<>(Team.class);

    private Phase phase = Phase.LOBBY;
    private Arena arena;
    private Team attackers = Team.BIRU, voter;
    private UUID captain;
    private boolean overtime;
    private int round, totalRounds, phaseTicks, stallTicks;
    private long ticks;

    public GameManager(GalahPanjang plugin) { this.plugin = plugin; }

    public Phase phase() { return phase; }
    public boolean running() { return phase != Phase.LOBBY; }
    public Arena arena() { return arena; }
    public PlayerData data(Player p) { return players.get(p.getUniqueId()); }
    public boolean isCaptain(Player p) { return p.getUniqueId().equals(captain); }
    public boolean isAttacker(PlayerData d) { return d.team == attackers; }

    // ---------- lobby ----------

    public void join(Player p) {
        if (players.containsKey(p.getUniqueId())) { msg(p, "&eAnda sudah masuk."); return; }
        if (running()) { msg(p, "&cPerlawanan sedang berjalan."); return; }
        Arena a = Arena.load(plugin.getConfig());
        if (a == null || a.lobby() == null) { msg(p, "&cGelanggang belum disediakan."); return; }
        arena = a;
        players.put(p.getUniqueId(), new PlayerData(p));
        p.getInventory().clear();
        p.setGameMode(GameMode.ADVENTURE);
        p.setFoodLevel(20);
        p.teleport(a.lobby());
        giveCompass(p);
        broadcast("&a" + p.getName() + " &etelah masuk gelanggang! &7(" + players.size() + " pemain)");
        updateBoards();
    }

    public void leave(Player p) {
        PlayerData d = players.remove(p.getUniqueId());
        if (d == null) { msg(p, "&cAnda tidak berada dalam permainan."); return; }
        p.removePotionEffect(PotionEffectType.SPEED);
        d.restore(p);
        broadcast("&7" + p.getName() + " telah keluar.");
        if (!running()) return;
        if (count(Team.BIRU) == 0 || count(Team.MERAH) == 0) stop("Pasukan lawan tiada pemain.");
        else if (phase == Phase.PLAYING) checkAllOut();
    }

    public void chooseTeam(Player p, Team team) {
        PlayerData d = data(p);
        if (d == null || running()) { msg(p, "&cHanya boleh pilih pasukan di lobi."); return; }
        if (d.team != team && count(team) >= plugin.getConfig().getInt("match.max-team-size", 4)) {
            msg(p, "&cPasukan itu sudah penuh.");
            return;
        }
        d.team = team;
        msg(p, "&fAnda menyertai " + team.label + "&f.");
        updateBoards();
    }

    private void giveCompass(Player p) {
        p.getInventory().setItem(4, Text.tool(plugin, "team", Material.COMPASS,
                "&e&lPilih Pasukan", "&7Klik kanan untuk memilih"));
    }

    // ---------- match ----------

    public void start(Player admin) {
        if (running() || plugin.builder().busy()) { msg(admin, "&cBelum boleh mula sekarang."); return; }
        arena = Arena.load(plugin.getConfig());
        if (arena == null) { msg(admin, "&cGuna /galah buildmap dahulu."); return; }
        int min = Math.max(1, plugin.getConfig().getInt("match.min-team-size", 3));
        int max = Math.min(4, plugin.getConfig().getInt("match.max-team-size", 4));

        // Balance unassigned players without touching anyone's choice until we know it works
        Map<UUID, Team> picks = new LinkedHashMap<>();
        int biru = count(Team.BIRU), merah = count(Team.MERAH);
        for (PlayerData d : players.values()) {
            if (d.team != null) continue;
            Team t = biru <= merah ? Team.BIRU : Team.MERAH;
            if ((t == Team.BIRU ? biru : merah) >= max) continue;
            picks.put(d.id, t);
            if (t == Team.BIRU) biru++; else merah++;
        }
        if (biru != merah || biru < min || biru > max) {
            msg(admin, "&cPasukan tidak seimbang: Biru " + biru + ", Merah " + merah
                    + " (perlu sama banyak, " + min + "-" + max + " seorang).");
            return;
        }
        picks.forEach((id, t) -> players.get(id).team = t);

        totalRounds = Math.max(1, plugin.getConfig().getInt("match.rounds", 3));
        score.put(Team.BIRU, 0);
        score.put(Team.MERAH, 0);
        round = 0;
        overtime = false;
        nextRound();
    }

    private void nextRound() {
        round++;
        boolean decider = round == totalRounds && totalRounds >= 3;
        if (!decider) {
            prepare(round % 2 == 1 ? Team.BIRU : Team.MERAH);
            return;
        }
        int diff = score.get(Team.BIRU) - score.get(Team.MERAH);
        Team trailing = diff < 0 ? Team.BIRU : diff > 0 ? Team.MERAH
                : (Math.random() < 0.5 ? Team.BIRU : Team.MERAH);
        if (!"CAPTAIN_VOTE".equalsIgnoreCase(plugin.getConfig().getString("match.final-round-mode"))) {
            prepare(trailing);
            return;
        }
        voter = trailing;
        captain = members(trailing).get(0).id;
        phase = Phase.VOTE;
        phaseTicks = 200;
        broadcast("&eKapten " + trailing.label + " &esedang memilih: serang atau jaga?");
        Player p = Bukkit.getPlayer(captain);
        if (p != null) Menus.openVote(p);
    }

    public void vote(Player p, boolean attack) {
        if (phase != Phase.VOTE || !isCaptain(p)) return;
        p.closeInventory();
        prepare(attack ? voter : voter.other());
    }

    private void prepare(Team attacking) {
        attackers = attacking;
        captain = null;
        swept.clear();
        phase = Phase.COUNTDOWN;
        phaseTicks = 100;

        int a = 0, g = 0;
        int size = count(attacking);
        // 3v3 leaves line 3 open; 4v4 covers all lines
        int[] posts = count(attacking.other()) == 3 ? new int[]{1, 2, 4} : new int[]{1, 2, 3, 4};
        for (PlayerData d : players.values()) {
            Player p = Bukkit.getPlayer(d.id);
            if (p == null) continue;
            d.out = false;
            d.returning = false;
            d.progress = 0;
            d.guard = 0;
            p.closeInventory();
            p.getInventory().clear();
            p.removePotionEffect(PotionEffectType.SPEED);
            p.setCooldown(Material.FEATHER, 0);
            p.setCooldown(Material.BLAZE_ROD, 0);
            if (d.team == null) {
                p.teleport(arena.lobby());
            } else if (d.team == attacking) {
                p.teleport(arena.startSpawn(a++, size));
                p.getInventory().setItem(0, Text.tool(plugin, "dash", Material.FEATHER,
                        "&b&lAcah & Pecut", "&7Klik kanan: pecutan pantas"));
                title(p, "&a&lPENYERANG", "&fLepasi garisan, kemudian pulang!");
            } else {
                d.guard = posts[g++ % posts.length];
                p.teleport(arena.guardPost(d.guard));
                p.getInventory().setItem(0, Text.tool(plugin, "lunge", Material.BLAZE_ROD,
                        "&6&lTangan Panjang", "&7Klik kanan: terkam di garisan"));
                title(p, "&c&lPENJAGA", d.guard == 1 ? "&fAnda Kepala!" : "&fJaga Garisan " + d.guard);
            }
        }
        broadcast("&6" + roundName() + ": " + attacking.label + " &fmenyerang!");
        updateBoards();
    }

    public void tick() {
        ticks++;
        if (ticks % 20 == 0) updateBoards();
        switch (phase) {
            case LOBBY -> { }
            case VOTE -> { if (--phaseTicks <= 0) prepare(voter); } // no vote: attack
            case COUNTDOWN -> {
                if (phaseTicks % 20 == 0 && phaseTicks > 0)
                    each(p -> title(p, "&e&l" + phaseTicks / 20, "&fSedia..."));
                if (--phaseTicks <= 0) {
                    phase = Phase.PLAYING;
                    phaseTicks = 20 * plugin.getConfig().getInt(
                            overtime ? "match.overtime-seconds" : "match.round-seconds", overtime ? 60 : 180);
                    stallTicks = 0;
                    each(p -> title(p, "&a&lMULA!", ""));
                    sound(Sound.ENTITY_PLAYER_LEVELUP);
                }
            }
            case PLAYING -> playTick();
            case BREAK -> { if (--phaseTicks <= 0) advance(); }
        }
    }

    private void playTick() {
        if (--phaseTicks <= 0) { endRound("Masa tamat!"); return; }

        boolean decider = overtime || (round == totalRounds && totalRounds >= 3);
        int limit = 20 * plugin.getConfig().getInt(
                decider ? "anti-stall.final-round-seconds" : "anti-stall.seconds", 25);
        if (++stallTicks >= limit) {
            stallTicks = 0;
            broadcast("&c&lMASA SERANGAN! &fPenyerang terlalu lambat, Penjaga makin laju!");
            sound(Sound.EVENT_RAID_HORN);
            forGuards(p -> p.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 100, 0)));
        }

        double range = plugin.getConfig().getDouble("tagging.proximity", 0.8);
        forGuards(guard -> {
            for (PlayerData d : members(attackers)) {
                Player target = Bukkit.getPlayer(d.id);
                if (target == null || d.out || !target.getWorld().equals(guard.getWorld())) continue;
                Vector gap = target.getLocation().toVector().subtract(guard.getLocation().toVector());
                if (Math.abs(gap.getY()) < 1.5 && Math.hypot(gap.getX(), gap.getZ()) <= range)
                    tag(guard, target);
            }
        });
    }

    public void tag(Player guard, Player target) {
        if (phase != Phase.PLAYING) return;
        PlayerData g = data(guard), t = data(target);
        if (g == null || t == null || g.guard == 0 || !isAttacker(t) || t.out) return;
        if (arena.inSafeZone(target.getLocation())
                || !arena.isOnGuardLine(guard.getLocation(), g.guard)) return;
        t.out = true;
        swept.remove(t.id);
        Location at = target.getLocation();
        at.getWorld().strikeLightningEffect(at);
        at.getWorld().spawnParticle(Particle.CRIT, at.add(0, 1, 0), 30, 0.3, 0.6, 0.3, 0.1);
        target.getInventory().clear();
        target.teleport(arena.spectator(t.team));
        title(target, "&c&lTERKILAS!", "&fTunggu di bangsal pasukan.");
        broadcast("&c" + target.getName() + " &fterkilas oleh &e" + guard.getName() + "&f!");
        checkAllOut();
        updateBoards();
    }

    private void checkAllOut() {
        if (members(attackers).stream().allMatch(d -> d.out)) endRound("Semua Penyerang terkilas!");
    }

    /** Called when an active attacker moves. */
    public void attackerMoved(Player p, PlayerData d, Location to) {
        int passed = arena.linesPassed(to.getX(), d.returning);
        if (passed > d.progress) {
            d.progress = passed;
            stallTicks = 0;
        }
        if (!d.returning && arena.inEnd(to)) {
            d.returning = true;
            d.progress = 0;
            title(p, "&6&lPUSING BALIK!", "&fLari pulang ke garisan mula!");
            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 1f, 1.5f);
        } else if (d.returning && arena.inStart(to)) {
            d.returning = false;
            d.progress = 0;
            score.merge(d.team, 1, Integer::sum);
            broadcast("&a+1 Mata! &f" + p.getName() + " selamat pulang untuk " + d.team.label + "&f!");
            sound(Sound.ENTITY_EXPERIENCE_ORB_PICKUP);
            if (overtime) { endRound("Larian kemenangan!"); return; }
            swept.add(d.id);
            List<UUID> alive = members(attackers).stream().filter(x -> !x.out).map(x -> x.id).toList();
            if (alive.size() >= 2 && swept.containsAll(alive)) {
                score.merge(attackers, 2, Integer::sum);
                swept.clear();
                broadcast("&6&lSAPU BERSIH! &f+2 Mata bonus untuk " + attackers.label);
                sound(Sound.UI_TOAST_CHALLENGE_COMPLETE);
            }
            updateBoards();
        }
    }

    public void forceNext() {
        if (phase == Phase.PLAYING || phase == Phase.COUNTDOWN) endRound("Pusingan ditamatkan oleh admin.");
        else if (phase == Phase.BREAK) advance();
    }

    private void endRound(String reason) {
        phase = Phase.BREAK;
        phaseTicks = 120;
        each(p -> {
            p.removePotionEffect(PotionEffectType.SPEED);
            title(p, "&e&lTAMAT!", "&f" + reason);
        });
        broadcast("&e" + reason + " &9Biru " + score.get(Team.BIRU) + " &7- &c" + score.get(Team.MERAH) + " Merah");
    }

    private void advance() {
        if (overtime) {
            // Scoring one round trip wins sudden death; otherwise the defenders held on.
            int diff = score.get(Team.BIRU) - score.get(Team.MERAH);
            finish(diff > 0 ? Team.BIRU : diff < 0 ? Team.MERAH : attackers.other());
        } else if (round < totalRounds) {
            nextRound();
        } else if (!score.get(Team.BIRU).equals(score.get(Team.MERAH))) {
            finish(score.get(Team.BIRU) > score.get(Team.MERAH) ? Team.BIRU : Team.MERAH);
        } else {
            overtime = true;
            broadcast("&c&lSERI! &fMasa tambahan: larian penentuan!");
            prepare(Math.random() < 0.5 ? Team.BIRU : Team.MERAH);
        }
    }

    private void finish(Team winner) {
        broadcast("&6&lJUARA GALAH PANJANG: " + winner.label + "&6&l!");
        each(p -> title(p, "&6&lJUARA!", winner.label));
        sound(Sound.UI_TOAST_CHALLENGE_COMPLETE);
        reset();
    }

    public void stop(String reason) {
        if (!running()) return;
        broadcast("&cPerlawanan dihentikan. " + reason);
        reset();
    }

    /** Back to the lobby; players stay joined and keep their teams. */
    private void reset() {
        phase = Phase.LOBBY;
        overtime = false;
        captain = null;
        each(p -> {
            PlayerData d = data(p);
            d.out = false;
            d.guard = 0;
            p.closeInventory();
            p.getInventory().clear();
            p.removePotionEffect(PotionEffectType.SPEED);
            p.teleport(arena.lobby());
            giveCompass(p);
        });
        updateBoards();
    }

    public void shutdown() {
        phase = Phase.LOBBY;
        for (PlayerData d : players.values()) {
            Player p = Bukkit.getPlayer(d.id);
            if (p != null) d.restore(p);
        }
        players.clear();
    }

    // ---------- helpers ----------

    private void updateBoards() {
        for (PlayerData d : players.values()) {
            Player p = Bukkit.getPlayer(d.id);
            if (p == null) continue;
            String role = d.team == null ? "&7Belum pilih"
                    : !running() ? d.team.label
                    : isAttacker(d) ? (d.out ? "&7Terkilas" : d.returning ? "&6Penyerang (Pulang)" : "&aPenyerang (Pergi)")
                    : d.guard == 1 ? "&cKepala (Garis 1)" : "&cPenjaga Garis " + d.guard;
            int seconds = phase == Phase.PLAYING ? phaseTicks / 20 : 0;
            long alive = members(attackers).stream().filter(x -> !x.out).count();
            Board.show(p, d, players.keySet(), running()
                    ? List.of("&f" + roundName(),
                        "&fMasa: &e" + String.format("%d:%02d", seconds / 60, seconds % 60),
                        "&9Biru: &f" + score.get(Team.BIRU),
                        "&cMerah: &f" + score.get(Team.MERAH),
                        "&fPenyerang hidup: &a" + alive,
                        "&fPeranan: " + role)
                    : List.of("&fMenunggu pemain...",
                        "&9Biru: &f" + count(Team.BIRU),
                        "&cMerah: &f" + count(Team.MERAH),
                        "&fPasukan: " + role));
        }
    }

    private String roundName() {
        return overtime ? "Masa Tambahan" : "Pusingan " + round + "/" + totalRounds;
    }

    private List<PlayerData> members(Team t) {
        return players.values().stream().filter(d -> d.team == t).toList();
    }

    private int count(Team t) { return members(t).size(); }

    private void each(java.util.function.Consumer<Player> action) {
        for (UUID id : new ArrayList<>(players.keySet())) {
            Player p = Bukkit.getPlayer(id);
            if (p != null) action.accept(p);
        }
    }

    private void forGuards(java.util.function.Consumer<Player> action) {
        each(p -> {
            if (phase == Phase.PLAYING && data(p).guard != 0) action.accept(p);
        });
    }

    private void broadcast(String s) { each(p -> msg(p, s)); }
    private void sound(Sound s) { each(p -> p.playSound(p.getLocation(), s, 1f, 1f)); }
    private static void msg(Player p, String s) { p.sendMessage(Text.c("&8[&6Galah&8] &r" + s)); }
    private static void title(Player p, String main, String sub) {
        p.sendTitle(Text.c(main), Text.c(sub), 0, 30, 10);
    }
}
