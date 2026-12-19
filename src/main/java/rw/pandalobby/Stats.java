package rw.pandalobby;

import org.bukkit.Bukkit;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.io.File;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Kills, deaths and play time, counted separately for every world group. Files: plugins/PANDA.lobby/stats/uuid.yml */
final class Stats implements Listener {
    private final PandaLobby pl;
    private final File dir;
    private final Map<UUID, YamlConfiguration> data = new HashMap<>();
    private final Map<UUID, Long> since = new HashMap<>();
    private final Map<UUID, String> cur = new HashMap<>();

    Stats(PandaLobby pl) {
        this.pl = pl;
        this.dir = new File(pl.getDataFolder(), "stats");
        dir.mkdirs();
        for (Player p : Bukkit.getOnlinePlayers()) start(p);
        pl.getServer().getScheduler().runTaskTimer(pl, this::flushAll, 20L * 300, 20L * 300);
    }

    private File file(UUID id) {
        return new File(dir, id + ".yml");
    }

    private void start(Player p) {
        UUID id = p.getUniqueId();
        data.put(id, YamlConfiguration.loadConfiguration(file(id)));
        since.put(id, System.currentTimeMillis());
        cur.put(id, pl.group(p.getWorld()));
    }

    private void addTime(UUID id) {
        Long s = since.get(id);
        String g = cur.get(id);
        YamlConfiguration y = data.get(id);
        if (s == null || g == null || y == null) return;
        long sec = (System.currentTimeMillis() - s) / 1000;
        if (sec <= 0) return;
        y.set("g." + g + ".playtime", y.getLong("g." + g + ".playtime", 0) + sec);
        since.put(id, s + sec * 1000);
    }

    private void write(UUID id) {
        YamlConfiguration y = data.get(id);
        if (y == null) return;
        try {
            y.save(file(id));
        } catch (IOException e) {
            pl.getLogger().warning("Could not save stats " + id + ": " + e.getMessage());
        }
    }

    void flushAll() {
        for (UUID id : data.keySet()) {
            addTime(id);
            write(id);
        }
    }

    /** key = kills, deaths or playtime (seconds). */
    long get(UUID id, String group, String key) {
        YamlConfiguration y = data.get(id);
        if (y == null) {
            File f = file(id);
            if (!f.exists()) return 0;
            y = YamlConfiguration.loadConfiguration(f);
        } else {
            addTime(id);
        }
        return y.getLong("g." + group + "." + key, 0);
    }

    String group(UUID id) {
        return cur.get(id);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        start(e.getPlayer());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        UUID id = e.getPlayer().getUniqueId();
        addTime(id);
        write(id);
        data.remove(id);
        since.remove(id);
        cur.remove(id);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onWorld(PlayerChangedWorldEvent e) {
        UUID id = e.getPlayer().getUniqueId();
        addTime(id);
        cur.put(id, pl.group(e.getPlayer().getWorld()));
        since.put(id, System.currentTimeMillis());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDeath(PlayerDeathEvent e) {
        Player v = e.getPlayer();
        String g = pl.group(v.getWorld());
        bump(v.getUniqueId(), g, "deaths");
        Player k = v.getKiller();
        if (k != null && !k.equals(v)) bump(k.getUniqueId(), g, "kills");
    }

    private void bump(UUID id, String g, String key) {
        YamlConfiguration y = data.get(id);
        if (y == null) return;
        y.set("g." + g + "." + key, y.getLong("g." + g + "." + key, 0) + 1);
    }
}
