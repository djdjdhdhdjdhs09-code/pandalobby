package rw.pandalobby;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * The lobby rules, all in this one plugin (worlds = protect-worlds):
 * no hunger and no damage, void rescue, no mobs, fixed day and clear weather, join / quit messages, adventure mode.
 * Every rule can be turned off in the "rules:" part of config.yml.
 */
final class Rules implements Listener {
    private static final Set<EntityDamageEvent.DamageCause> KEEP = EnumSet.of(
            EntityDamageEvent.DamageCause.VOID, EntityDamageEvent.DamageCause.KILL, EntityDamageEvent.DamageCause.SUICIDE,
            EntityDamageEvent.DamageCause.CUSTOM, EntityDamageEvent.DamageCause.ENTITY_ATTACK,
            EntityDamageEvent.DamageCause.ENTITY_SWEEP_ATTACK, EntityDamageEvent.DamageCause.PROJECTILE);
    private static final Set<CreatureSpawnEvent.SpawnReason> OK_SPAWN = EnumSet.of(
            CreatureSpawnEvent.SpawnReason.CUSTOM, CreatureSpawnEvent.SpawnReason.COMMAND,
            CreatureSpawnEvent.SpawnReason.SPAWNER_EGG, CreatureSpawnEvent.SpawnReason.DEFAULT);
    private final PandaLobby pl;

    Rules(PandaLobby pl) {
        this.pl = pl;
        Bukkit.getScheduler().runTaskTimer(pl, this::tick, 40L, 10L);
    }

    private boolean on(String rule) {
        return pl.getConfig().getBoolean("rules." + rule, true);
    }

    /** The lobby worlds: protect-worlds, or the world set by /setlobby when that list is empty. */
    private List<World> lobbyWorlds() {
        List<World> out = new ArrayList<>();
        List<String> names = pl.getConfig().getStringList("protect-worlds");
        if (names.isEmpty() && pl.lobbyWorldName() != null) names = List.of(pl.lobbyWorldName());
        for (String n : names) {
            World w = Bukkit.getWorld(n);
            if (w != null) out.add(w);
        }
        return out;
    }

    private boolean lobby(World w) {
        return lobbyWorlds().contains(w);
    }

    private boolean owner(Player p) {
        for (String n : pl.getConfig().getStringList("protect-owners")) if (n.equalsIgnoreCase(p.getName())) return true;
        return false;
    }

    /** Every half second: void rescue, noon, clear weather. */
    private void tick() {
        for (World w : lobbyWorlds()) {
            if (on("fixed-day")) {
                w.setTime(6000L);
                if (w.hasStorm()) w.setStorm(false);
                if (w.isThundering()) w.setThundering(false);
            }
            if (!on("void-rescue")) continue;
            for (Player p : w.getPlayers()) {
                if (p.getLocation().getY() >= w.getMinHeight() - 5) continue;
                Location to = pl.lobby();
                if (to == null || !to.getWorld().equals(w)) to = w.getSpawnLocation().add(0.5, 0, 0.5);
                p.setFallDistance(0f);
                p.teleportAsync(to);
                p.playSound(p.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, 0.6f, 1.2f);
            }
        }
    }

    /** No fall, fire, drowning and other damage in the lobby. Fighting is handled by Protect (no PvP). */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent e) {
        if (!on("no-damage") || !(e.getEntity() instanceof Player p) || !lobby(p.getWorld())) return;
        if (!KEEP.contains(e.getCause())) e.setCancelled(true);
    }

    /** No hunger in the lobby (eating still works). */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onFood(FoodLevelChangeEvent e) {
        if (!on("no-damage") || !(e.getEntity() instanceof Player p) || !lobby(p.getWorld())) return;
        if (e.getFoodLevel() < p.getFoodLevel()) e.setCancelled(true);
    }

    /** No natural mobs in the lobby. NPCs, commands and spawn eggs of the owner still work. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onSpawn(CreatureSpawnEvent e) {
        if (!on("no-mobs") || !lobby(e.getLocation().getWorld())) return;
        if (!OK_SPAWN.contains(e.getSpawnReason())) e.setCancelled(true);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        String m = pl.getConfig().getString("rules.join-message", "default");
        if (!m.equalsIgnoreCase("default")) {
            e.joinMessage(m.isBlank() ? null : msg(m, e.getPlayer()));
        }
        Player p = e.getPlayer();
        // after the lobby teleport: set the lobby game mode
        Bukkit.getScheduler().runTaskLater(pl, () -> {
            if (p.isOnline() && lobby(p.getWorld())) enter(p);
        }, 25L);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        String m = pl.getConfig().getString("rules.quit-message", "default");
        if (!m.equalsIgnoreCase("default")) {
            e.quitMessage(m.isBlank() ? null : msg(m, e.getPlayer()));
        }
    }

    @EventHandler
    public void onWorld(PlayerChangedWorldEvent e) {
        Player p = e.getPlayer();
        if (lobby(p.getWorld())) {
            enter(p);
        } else if (lobby(e.getFrom())) {
            leave(p);
        }
    }

    private Component msg(String mini, Player p) {
        return PandaLobby.MM.deserialize(mini.replace("<panda>", pl.getConfig().getString("panda", "")).replace("<player>", p.getName()));
    }

    private static GameMode mode(String s) {
        try {
            return s == null || s.isBlank() ? null : GameMode.valueOf(s.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private void enter(Player p) {
        if (on("no-damage")) {
            p.setFoodLevel(20);
            p.setSaturation(20f);
        }
        GameMode gm = mode(pl.getConfig().getString("rules.lobby-gamemode", "ADVENTURE"));
        if (gm != null && !owner(p)) p.setGameMode(gm);
    }

    /** Back to the normal game mode, but only if the lobby game mode was what the player had. */
    private void leave(Player p) {
        GameMode lobbyMode = mode(pl.getConfig().getString("rules.lobby-gamemode", "ADVENTURE"));
        GameMode outside = mode(pl.getConfig().getString("rules.other-gamemode", "SURVIVAL"));
        if (lobbyMode != null && outside != null && !owner(p) && p.getGameMode() == lobbyMode) p.setGameMode(outside);
    }
                  }
