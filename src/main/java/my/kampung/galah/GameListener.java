package my.kampung.galah;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.*;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.util.Vector;

public final class GameListener implements Listener {
    private final GalahPanjang plugin;

    public GameListener(GalahPanjang plugin) { this.plugin = plugin; }

    private PlayerData data(Player p) { return plugin.game().data(p); }

    @EventHandler(ignoreCancelled = true)
    public void onMove(PlayerMoveEvent e) {
        Player p = e.getPlayer();
        PlayerData d = data(p);
        GameManager game = plugin.game();
        Location to = e.getTo();
        if (d == null || d.team == null || !game.running() || to == null) return;
        Arena a = game.arena();
        if (!to.getWorld().equals(a.world())) return;

        if (game.phase() == GameManager.Phase.COUNTDOWN) {
            Location from = e.getFrom();
            if (from.getX() != to.getX() || from.getZ() != to.getZ()) {
                Location hold = from.clone();
                hold.setYaw(to.getYaw());
                hold.setPitch(to.getPitch());
                e.setTo(hold);
            }
            return;
        }
        if (game.phase() != GameManager.Phase.PLAYING) return;

        if (d.guard != 0) {
            Location fixed = a.clampToGuard(to, d.guard);
            if (fixed.distanceSquared(to) > 1.0E-6) e.setTo(fixed);
        } else if (game.isAttacker(d) && !d.out) {
            Location fixed = to.clone();
            a.clampToCourt(fixed); // no running around the lines
            if (fixed.distanceSquared(to) > 1.0E-6) e.setTo(fixed);
            game.attackerMoved(p, d, fixed);
        } else if (a.inCourt(to)) {
            e.setTo(a.spectator(d.team));
        }
    }

    @EventHandler
    public void onDamage(EntityDamageEvent e) {
        if (!(e.getEntity() instanceof Player victim) || data(victim) == null) return;
        e.setCancelled(true);
        if (e instanceof EntityDamageByEntityEvent hit && hit.getDamager() instanceof Player attacker
                && data(attacker) != null && attacker.getWorld().equals(victim.getWorld())
                && attacker.getLocation().distance(victim.getLocation())
                <= plugin.getConfig().getDouble("tagging.hit-range", 2.2)) {
            plugin.game().tag(attacker, victim);
        }
    }

    // Right-clicking air arrives already "cancelled", so do not ignore cancelled events.
    @EventHandler(priority = EventPriority.HIGH)
    public void onUse(PlayerInteractEvent e) {
        Player p = e.getPlayer();
        PlayerData d = data(p);
        if (d == null) return;
        e.setCancelled(true);
        if (e.getHand() != EquipmentSlot.HAND
                || (e.getAction() != Action.RIGHT_CLICK_AIR && e.getAction() != Action.RIGHT_CLICK_BLOCK)) return;
        String tool = Text.toolId(plugin, e.getItem());
        if (tool == null) return;
        if (tool.equals("team")) {
            Menus.openTeam(p);
            return;
        }
        if (plugin.game().phase() != GameManager.Phase.PLAYING) return;
        Vector look = p.getLocation().getDirection().setY(0);
        if (look.lengthSquared() < 0.01) return;
        look.normalize();

        if (tool.equals("dash") && !d.out && !p.hasCooldown(Material.FEATHER)) {
            p.setCooldown(Material.FEATHER, 200);
            p.setVelocity(look.multiply(0.9).setY(0.15));
        } else if (tool.equals("lunge") && d.guard != 0 && !p.hasCooldown(Material.BLAZE_ROD)) {
            p.setCooldown(Material.BLAZE_ROD, 240);
            Arena a = plugin.game().arena();
            Location at = p.getLocation();
            boolean alongZ = d.guard != 1;
            if (d.guard == 1) {
                boolean onFront = at.getX() >= a.lines()[0] && at.getX() <= a.lines()[0] + 1;
                boolean onSpine = at.getZ() >= a.spineZ() && at.getZ() <= a.spineZ() + 1;
                alongZ = onFront && (!onSpine || Math.abs(look.getZ()) > Math.abs(look.getX()));
            }
            double sign = Math.signum(alongZ ? look.getZ() : look.getX());
            p.setVelocity(new Vector(alongZ ? 0 : sign * 1.1, 0.1, alongZ ? sign * 1.1 : 0));
        }
    }

    @EventHandler
    public void onMenu(InventoryClickEvent e) {
        if (!(e.getWhoClicked() instanceof Player p)) return;
        if (!(e.getInventory().getHolder() instanceof Menus.Holder menu)) {
            if (data(p) != null) e.setCancelled(true);
            return;
        }
        e.setCancelled(true);
        if (e.getClickedInventory() != e.getInventory()) return;
        int slot = e.getSlot();
        switch (menu.type) {
            case TEAM -> {
                if (slot != 2 && slot != 6) return;
                p.closeInventory();
                plugin.game().chooseTeam(p, slot == 2 ? Team.BIRU : Team.MERAH);
            }
            case VOTE -> {
                if (slot == 2 || slot == 6) plugin.game().vote(p, slot == 2);
            }
            case ADMIN -> {
                String action = switch (slot) {
                    case 10 -> "buildmap";
                    case 19 -> "buildend";
                    case 11 -> "undomap";
                    case 12 -> "setlobby";
                    case 14 -> "start";
                    case 15 -> "stop";
                    case 16 -> "nextround";
                    default -> null;
                };
                if (action == null) return;
                p.closeInventory();
                GalahCommand.admin(plugin, p, action);
            }
        }
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (e.getInventory().getHolder() instanceof Menus.Holder
                || (e.getWhoClicked() instanceof Player p && data(p) != null)) e.setCancelled(true);
    }

    @EventHandler
    public void onDrop(PlayerDropItemEvent e) {
        if (data(e.getPlayer()) != null) e.setCancelled(true);
    }

    @EventHandler
    public void onSwap(PlayerSwapHandItemsEvent e) {
        if (data(e.getPlayer()) != null) e.setCancelled(true);
    }

    @EventHandler
    public void onBreak(BlockBreakEvent e) {
        if (data(e.getPlayer()) != null) e.setCancelled(true);
    }

    @EventHandler
    public void onPlace(BlockPlaceEvent e) {
        if (data(e.getPlayer()) != null) e.setCancelled(true);
    }

    @EventHandler
    public void onFood(FoodLevelChangeEvent e) {
        if (e.getEntity() instanceof Player p && data(p) != null) e.setCancelled(true);
    }

    // Stops endermen and other mobs spawning on the court.
    @EventHandler
    public void onSpawn(org.bukkit.event.entity.CreatureSpawnEvent e) {
        if (e.getSpawnReason() != org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason.NATURAL) return;
        if (!e.getLocation().getWorld().getName().equals(plugin.getConfig().getString("arena.world"))) return;
        Arena a = Arena.load(plugin.getConfig());
        if (a != null && a.inCourt(e.getLocation())) e.setCancelled(true);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        if (data(e.getPlayer()) != null) plugin.game().leave(e.getPlayer());
    }
}
