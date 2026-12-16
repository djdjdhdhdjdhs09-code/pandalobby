package rw.pandalobby;

import org.bukkit.World;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Hanging;
import org.bukkit.entity.ItemFrame;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockBurnEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockIgniteEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.hanging.HangingBreakByEntityEvent;
import org.bukkit.event.hanging.HangingPlaceEvent;
import org.bukkit.event.player.PlayerArmorStandManipulateEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;

import java.util.List;

/**
 * Lobby protection without any other plugin. In the protect-worlds nobody (not even an OP) can break, place or use
 * blocks, empty buckets, touch frames and armor stands, or fight other players. Only the names in protect-owners
 * can do everything. NPCs and the selector item still work (their clicks are not blocked here).
 */
final class Protect implements Listener {
    private final PandaLobby pl;

    Protect(PandaLobby pl) {
        this.pl = pl;
    }

    private boolean protectedWorld(World w) {
        List<String> l = pl.getConfig().getStringList("protect-worlds");
        if (l.isEmpty()) {
            String lw = pl.lobbyWorldName();
            return lw != null && lw.equals(w.getName());
        }
        return l.contains(w.getName());
    }

    private boolean owner(Player p) {
        for (String n : pl.getConfig().getStringList("protect-owners")) if (n.equalsIgnoreCase(p.getName())) return true;
        return false;
    }

    /** True when this player is stopped from changing things in this world. */
    private boolean stop(Player p, World w) {
        return p != null && protectedWorld(w) && !owner(p);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onBreak(BlockBreakEvent e) {
        if (stop(e.getPlayer(), e.getBlock().getWorld())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onPlace(BlockPlaceEvent e) {
        if (stop(e.getPlayer(), e.getBlock().getWorld())) e.setCancelled(true);
    }

    /** Doors, chests, buttons, farmland trampling and items in hand are denied. The selector item is handled in Menu. */
    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEvent e) {
        if (!stop(e.getPlayer(), e.getPlayer().getWorld())) return;
        e.setUseInteractedBlock(Event.Result.DENY);
        e.setUseItemInHand(Event.Result.DENY);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onBucketEmpty(PlayerBucketEmptyEvent e) {
        if (stop(e.getPlayer(), e.getBlock().getWorld())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onBucketFill(PlayerBucketFillEvent e) {
        if (stop(e.getPlayer(), e.getBlock().getWorld())) e.setCancelled(true);
    }

    /** Only item frames are blocked here. Other entities (NPCs) keep working. */
    @EventHandler(priority = EventPriority.HIGH)
    public void onFrame(PlayerInteractEntityEvent e) {
        if (e.getRightClicked() instanceof ItemFrame && stop(e.getPlayer(), e.getPlayer().getWorld())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onStand(PlayerArmorStandManipulateEvent e) {
        if (stop(e.getPlayer(), e.getPlayer().getWorld())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onHangingBreak(HangingBreakByEntityEvent e) {
        Player p = player(e.getRemover());
        if (stop(p, e.getEntity().getWorld())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onHangingPlace(HangingPlaceEvent e) {
        if (stop(e.getPlayer(), e.getEntity().getWorld())) e.setCancelled(true);
    }

    /** No PvP. Hitting frames and armor stands is blocked too. NPCs can still be hit/clicked. */
    @EventHandler(priority = EventPriority.HIGH)
    public void onDamage(EntityDamageByEntityEvent e) {
        Player attacker = player(e.getDamager());
        if (attacker == null || !stop(attacker, e.getEntity().getWorld())) return;
        Entity v = e.getEntity();
        if (v instanceof Player || v instanceof Hanging || v instanceof ArmorStand) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onEntityExplode(EntityExplodeEvent e) {
        if (protectedWorld(e.getEntity().getWorld())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onBlockExplode(BlockExplodeEvent e) {
        if (protectedWorld(e.getBlock().getWorld())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onBurn(BlockBurnEvent e) {
        if (protectedWorld(e.getBlock().getWorld())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onIgnite(BlockIgniteEvent e) {
        if (protectedWorld(e.getBlock().getWorld()) && (e.getPlayer() == null || !owner(e.getPlayer()))) e.setCancelled(true);
    }

    /** The player behind an entity: the player itself, or the shooter of an arrow, snowball and so on. */
    private static Player player(Entity d) {
        if (d instanceof Player p) return p;
        if (d instanceof Projectile pr && pr.getShooter() instanceof Player sp) return sp;
        return null;
    }
          }
