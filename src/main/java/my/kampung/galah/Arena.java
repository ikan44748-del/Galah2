package my.kampung.galah;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;

import java.util.List;

/** Court geometry read from config. The court length runs along +X, width along Z. */
public record Arena(World world, int floorY, int minZ, int maxZ, int spineZ,
                    int[] lines, int startMin, int startMax, int endMin, int endMax,
                    Location lobby, Location spectatorBlue, Location spectatorRed) {

    public static Arena load(FileConfiguration cfg) {
        ConfigurationSection a = cfg.getConfigurationSection("arena");
        if (a == null) return null;
        World w = Bukkit.getWorld(a.getString("world", ""));
        List<Integer> l = a.getIntegerList("lines");
        if (w == null || l.size() != 4) return null;
        return new Arena(w, a.getInt("floor-y"), a.getInt("court.min-z"), a.getInt("court.max-z"),
                a.getInt("spine-z"), l.stream().mapToInt(Integer::intValue).toArray(),
                a.getInt("start-zone.min-x"), a.getInt("start-zone.max-x"),
                a.getInt("end-zone.min-x"), a.getInt("end-zone.max-x"),
                a.getLocation("lobby"), a.getLocation("spectator.blue"), a.getLocation("spectator.red"));
    }

    public Location spectator(Team t) { return t == Team.BIRU ? spectatorBlue : spectatorRed; }

    public boolean inCourt(Location l) {
        return l.getWorld().equals(world)
                && l.getX() >= startMin && l.getX() < endMax + 1
                && l.getZ() >= minZ && l.getZ() < maxZ + 1
                && l.getY() > floorY - 1 && l.getY() < floorY + 8;
    }

    public boolean inStart(Location l) { return l.getX() < lines[0]; }
    public boolean inEnd(Location l) { return l.getX() >= lines[3] + 1; }
    public boolean inSafeZone(Location l) { return inStart(l) || inEnd(l); }

    public void clampToCourt(Location l) {
        l.setX(clamp(l.getX(), startMin + 0.3, endMax + 0.7));
        l.setZ(clamp(l.getZ(), minZ + 0.3, maxZ + 0.7));
    }

    /** Nearest point a guard may stand on. Kepala (1) owns line 1 and the spine. */
    public Location clampToGuard(Location from, int guard) {
        Location onLine = from.clone();
        int x = lines[guard - 1];
        onLine.setX(clamp(from.getX(), x + 0.05, x + 0.95));
        onLine.setZ(clamp(from.getZ(), minZ + 0.3, maxZ + 0.7));
        if (guard != 1) return onLine;
        Location onSpine = from.clone();
        onSpine.setX(clamp(from.getX(), lines[0] + 0.05, lines[3] + 0.95));
        onSpine.setZ(clamp(from.getZ(), spineZ + 0.05, spineZ + 0.95));
        return from.distanceSquared(onLine) <= from.distanceSquared(onSpine) ? onLine : onSpine;
    }

    public boolean isOnGuardLine(Location l, int guard) {
        return clampToGuard(l, guard).distanceSquared(l) < 0.04;
    }

    /** Where a defender spawns. */
    public Location guardPost(int guard) {
        double z = (minZ + maxZ + 1) / 2.0;
        return new Location(world, lines[guard - 1] + 0.5, floorY + 1, z, 90f, 0f);
    }

    public Location startSpawn(int index, int count) {
        double width = maxZ - minZ + 1;
        return new Location(world, startMin + 1.5, floorY + 1,
                minZ + width * (index + 1) / (count + 1), -90f, 0f);
    }

    /** Lines fully passed, counted in the direction of travel. */
    public int linesPassed(double x, boolean returning) {
        int n = 0;
        for (int line : lines) if (returning ? x < line : x >= line + 1) n++;
        return n;
    }

    private static double clamp(double v, double min, double max) {
        return Math.max(min, Math.min(max, v));
    }
}
