package my.kampung.galah;

import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Rotatable;
import org.bukkit.block.data.type.Lantern;
import org.bukkit.block.data.type.Stairs;
import org.bukkit.block.TileState;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.bukkit.configuration.file.FileConfiguration;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.*;

/** Builds the 44 (X) by 28 (Z) court in batches. Coordinates below are local: x 0..43, y 0 = floor, z 0..27. */
public final class CourtBuilder {
    private static final int LEN = 44, WID = 28, TOP = 14, BOTTOM = -1;
    private final GalahPanjang plugin;
    private final File undoFile;
    private boolean busy;
    private Map<Integer, BlockData> plan;

    public CourtBuilder(GalahPanjang plugin) {
        this.plugin = plugin;
        this.undoFile = new File(plugin.getDataFolder(), "undo.txt");
    }

    public boolean busy() { return busy; }

    public void build(Player admin, String theme) {
        if (busy || plugin.game().running()) {
            admin.sendMessage(Text.c("&cTunggu sekejap, ada kerja atau perlawanan sedang berjalan."));
            return;
        }
        if (undoFile.exists()) {
            admin.sendMessage(Text.c("&cGelanggang lama masih ada. Guna /galah undomap dahulu."));
            return;
        }
        World w = admin.getWorld();
        int ox = admin.getLocation().getBlockX();
        int oy = admin.getLocation().getBlockY() - 1;
        int oz = admin.getLocation().getBlockZ();
        if (oy + BOTTOM < w.getMinHeight() || oy + TOP >= w.getMaxHeight()) {
            admin.sendMessage(Text.c("&cKetinggian tidak sesuai."));
            return;
        }

        // Snapshot first, so undo still works if the server stops mid-build.
        List<String> snapshot = new ArrayList<>();
        snapshot.add(w.getName() + "," + ox + "," + oy + "," + oz);
        for (int i = 0; i < volume(); i++) {
            Block b = blockAt(w, ox, oy, oz, i);
            BlockState state = b.getState();
            if (state instanceof TileState) {
                admin.sendMessage(Text.c("&cAda peti/papan tanda dalam kawasan ini. Pilih tempat lain."));
                return;
            }
            snapshot.add(b.getBlockData().getAsString());
        }
        try {
            plugin.getDataFolder().mkdirs();
            Files.write(undoFile.toPath(), snapshot);
        } catch (IOException e) {
            admin.sendMessage(Text.c("&cGagal simpan undo: " + e.getMessage()));
            return;
        }

        design();
        if (theme.equalsIgnoreCase("end")) plan.replaceAll((i, data) -> endTheme(data));
        Map<Integer, BlockData> result = plan;
        BlockData air = Material.AIR.createBlockData();
        admin.teleport(new Location(w, ox + 30.5, oy + 1, oz + 2.5));
        admin.sendMessage(Text.c("&eMembina gelanggang..."));
        run(w, ox, oy, oz, i -> result.getOrDefault(i, air), () -> {
            saveArena(w, ox, oy, oz);
            admin.sendMessage(Text.c("&aGelanggang siap! Taip /galah join, kemudian /galah start."));
        });
    }

    public void undo(Player admin) {
        if (busy || plugin.game().running()) {
            admin.sendMessage(Text.c("&cHentikan perlawanan atau tunggu binaan siap."));
            return;
        }
        if (!undoFile.exists()) {
            admin.sendMessage(Text.c("&cTiada apa untuk dibatalkan."));
            return;
        }
        try {
            List<String> lines = Files.readAllLines(undoFile.toPath());
            String[] head = lines.get(0).split(",");
            World w = Bukkit.getWorld(head[0]);
            if (w == null || lines.size() != volume() + 1) {
                admin.sendMessage(Text.c("&cFail undo tidak sah."));
                return;
            }
            run(w, Integer.parseInt(head[1]), Integer.parseInt(head[2]), Integer.parseInt(head[3]),
                    i -> Bukkit.createBlockData(lines.get(i + 1)), () -> {
                        undoFile.delete();
                        plugin.getConfig().set("arena", null);
                        plugin.saveConfig();
                        admin.sendMessage(Text.c("&aKawasan asal telah dipulihkan."));
                    });
        } catch (IOException e) {
            admin.sendMessage(Text.c("&cGagal baca undo: " + e.getMessage()));
        }
    }

    private interface Source { BlockData at(int index); }

    private void run(World w, int ox, int oy, int oz, Source source, Runnable done) {
        busy = true;
        int perTick = Math.max(50, plugin.getConfig().getInt("builder.blocks-per-tick", 600));
        int[] next = {0};
        Bukkit.getScheduler().runTaskTimer(plugin, task -> {
            for (int n = 0; n < perTick && next[0] < volume(); n++, next[0]++) {
                blockAt(w, ox, oy, oz, next[0]).setBlockData(source.at(next[0]), false);
            }
            if (next[0] >= volume()) {
                task.cancel();
                busy = false;
                done.run();
            }
        }, 1L, 1L);
    }

    private static int volume() { return LEN * WID * (TOP - BOTTOM + 1); }

    // Index order is bottom layer first, so supports exist before what sits on them.
    private static Block blockAt(World w, int ox, int oy, int oz, int i) {
        return w.getBlockAt(ox + i % LEN, oy + BOTTOM + i / (LEN * WID), oz + (i / LEN) % WID);
    }

    private void set(int x, int y, int z, BlockData data) {
        plan.put((y - BOTTOM) * LEN * WID + z * LEN + x, data);
    }

    private void set(int x, int y, int z, Material m) { set(x, y, z, m.createBlockData()); }

    private void design() {
        plan = new HashMap<>();
        Random random = new Random(1957);
        Material[] earth = {Material.PACKED_MUD, Material.PACKED_MUD, Material.COARSE_DIRT, Material.ROOTED_DIRT};

        for (int x = 0; x < LEN; x++) {
            for (int z = 0; z < WID; z++) {
                set(x, -1, z, Material.DIRT);
                boolean court = x >= 4 && x <= 39 && z >= 5 && z <= 22;
                set(x, 0, z, court ? earth[random.nextInt(earth.length)] : Material.GRASS_BLOCK);
                if (x >= 4 && x <= 7 && court)
                    set(x, 0, z, (x + z) % 2 == 0 ? Material.CYAN_TERRACOTTA : Material.BLUE_TERRACOTTA);
                if (x >= 36 && x <= 39 && court)
                    set(x, 0, z, (x + z) % 2 == 0 ? Material.LIME_TERRACOTTA : Material.YELLOW_TERRACOTTA);
                // Invisible walls and ceiling
                set(x, TOP, z, Material.BARRIER);
                if (x == 0 || x == LEN - 1 || z == 0 || z == WID - 1)
                    for (int y = 1; y < TOP; y++) set(x, y, z, Material.BARRIER);
            }
        }

        // Chalk: perimeter, four guard lines, spine
        for (int x = 4; x <= 39; x++) {
            chalk(x, 5);
            chalk(x, 22);
        }
        for (int z = 5; z <= 22; z++) {
            chalk(4, z);
            chalk(39, z);
            for (int line : new int[]{8, 17, 26, 35}) chalk(line, z);
        }
        for (int x = 8; x <= 35; x++) chalk(x, 13);
        for (int line : new int[]{8, 17, 26, 35}) {
            set(line, 0, 5, Material.QUARTZ_BLOCK);
            set(line, 0, 13, Material.QUARTZ_BLOCK);
            set(line, 0, 22, Material.QUARTZ_BLOCK);
        }

        pavilion(1, 1, Team.BIRU);
        pavilion(26, -1, Team.MERAH);

        // End banners, facing the court
        for (int z = 7; z <= 20; z += 4) {
            banner(2, z, Material.CYAN_BANNER, BlockFace.EAST);
            banner(41, z, Material.YELLOW_BANNER, BlockFace.WEST);
        }

        // Corner pillars with lanterns
        for (int x : new int[]{2, 41}) {
            for (int z : new int[]{3, 24}) {
                for (int y = 1; y <= 4; y++) set(x, y, z, Material.STRIPPED_SPRUCE_LOG);
                set(x, 5, z, Material.LANTERN);
            }
        }

        // Greenery
        for (int x : new int[]{3, 5, 7, 36, 38, 40}) {
            for (int z : new int[]{1, 26}) {
                if (x % 2 == 1) {
                    for (int y = 1; y <= 3 + x % 3; y++) set(x, y, z, Material.BAMBOO);
                } else {
                    set(x, 1, z, Material.FLOWERING_AZALEA);
                }
            }
        }
        for (int z = 6; z <= 21; z += 3) {
            set(1, 1, z, Material.FLOWERING_AZALEA);
            set(42, 1, z, Material.FLOWERING_AZALEA);
        }
    }

    /** Swaps kampung blocks for End blocks, keeping facing and other states. */
    private BlockData endTheme(BlockData data) {
        String full = data.getAsString();
        int cut = full.indexOf('[');
        String name = cut < 0 ? full : full.substring(0, cut);
        String states = cut < 0 ? "" : full.substring(cut);
        String swap = switch (name.replace("minecraft:", "")) {
            case "packed_mud" -> "black_concrete";
            case "coarse_dirt" -> "obsidian";
            case "rooted_dirt" -> "crying_obsidian";
            case "grass_block", "dirt" -> "end_stone";
            case "stripped_oak_log", "stripped_spruce_log" -> "purpur_pillar";
            case "spruce_stairs", "dark_oak_stairs" -> "purpur_stairs";
            case "dark_oak_slab" -> "purpur_slab";
            case "spruce_planks" -> "purpur_block";
            case "lantern" -> "soul_lantern";
            case "flowering_azalea" -> "end_rod";
            case "bamboo" -> "obsidian";
            default -> null;
        };
        if (swap == null) return data;
        boolean dropStates = swap.equals("end_stone") || swap.equals("obsidian") || swap.equals("end_rod");
        return Bukkit.createBlockData("minecraft:" + swap + (dropStates ? "" : states));
    }

    private void chalk(int x, int z) { set(x, 0, z, Material.WHITE_CONCRETE); }

    /** back = outermost z row, dir = step towards the court. */
    private void pavilion(int back, int dir, Team team) {
        BlockFace towardCourt = dir == 1 ? BlockFace.SOUTH : BlockFace.NORTH;
        Material banner = team == Team.BIRU ? Material.BLUE_BANNER : Material.RED_BANNER;
        Material carpet = team == Team.BIRU ? Material.BLUE_CARPET : Material.RED_CARPET;
        int mid = back + dir, front = back + 2 * dir;
        for (int x = 12; x <= 22; x++) {
            boolean post = (x - 12) % 5 == 0;
            if (post) {
                for (int y = 1; y <= 3; y++) {
                    set(x, y, back, Material.STRIPPED_OAK_LOG);
                    set(x, y, front, Material.STRIPPED_OAK_LOG);
                }
            } else {
                set(x, 1, back, stairs(Material.SPRUCE_STAIRS, towardCourt.getOppositeFace()));
                set(x, 2, back, team.wool);
                set(x, 1, mid, carpet);
            }
            set(x, 4, back, stairs(Material.SPRUCE_STAIRS, towardCourt));
            set(x, 4, front, stairs(Material.DARK_OAK_STAIRS, towardCourt.getOppositeFace()));
            set(x, 5, mid, Material.DARK_OAK_SLAB);
            set(x, 4, mid, Material.AIR);
        }
        for (int x : new int[]{14, 20}) {
            set(x, 5, mid, Material.SPRUCE_PLANKS);
            Lantern lantern = (Lantern) Material.LANTERN.createBlockData();
            lantern.setHanging(true);
            set(x, 4, mid, lantern);
        }
        banner(11, front, banner, towardCourt);
        banner(23, front, banner, towardCourt);
    }

    private BlockData stairs(Material m, BlockFace facing) {
        Stairs s = (Stairs) m.createBlockData();
        s.setFacing(facing);
        return s;
    }

    private void banner(int x, int z, Material m, BlockFace facing) {
        Rotatable r = (Rotatable) m.createBlockData();
        r.setRotation(facing);
        set(x, 1, z, r);
    }

    private void saveArena(World w, int ox, int oy, int oz) {
        FileConfiguration c = plugin.getConfig();
        c.set("arena", null);
        c.set("arena.world", w.getName());
        c.set("arena.floor-y", oy);
        c.set("arena.court.min-z", oz + 5);
        c.set("arena.court.max-z", oz + 22);
        c.set("arena.start-zone.min-x", ox + 4);
        c.set("arena.start-zone.max-x", ox + 7);
        c.set("arena.end-zone.min-x", ox + 36);
        c.set("arena.end-zone.max-x", ox + 39);
        c.set("arena.spine-z", oz + 13);
        c.set("arena.lines", List.of(ox + 8, ox + 17, ox + 26, ox + 35));
        c.set("arena.lobby", new Location(w, ox + 30.5, oy + 1, oz + 2.5, 0f, 0f));
        c.set("arena.spectator.blue", new Location(w, ox + 16.5, oy + 1, oz + 2.5, 0f, 0f));
        c.set("arena.spectator.red", new Location(w, ox + 16.5, oy + 1, oz + 25.5, 180f, 0f));
        plugin.saveConfig();
    }
}
