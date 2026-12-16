package rw.pandalobby;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Teleport with a small countdown under the crosshair (a subtitle, so it stays small). */
final class Tp {
    private final PandaLobby pl;
    private final Map<UUID, BukkitTask> running = new HashMap<>();

    Tp(PandaLobby pl) {
        this.pl = pl;
    }

    void go(Player p, Location to, int secs) {
        if (running.containsKey(p.getUniqueId())) {
            pl.say(p, "already-waiting", "<yellow>You are already teleporting.");
            return;
        }
        if (secs <= 0) {
            arrive(p, to);
            return;
        }
        final Location from = p.getLocation().clone();
        final boolean still = pl.getConfig().getBoolean("countdown.cancel-on-move", true);
        final int[] left = {secs};
        final int[] ticks = {0};
        show(p, secs, secs);
        BukkitTask t = new BukkitRunnable() {
            @Override
            public void run() {
                if (!p.isOnline()) {
                    abort(p);
                    return;
                }
                ticks[0] += 5;
                if (still && moved(from, p.getLocation())) {
                    abort(p);
                    p.clearTitle();
                    pl.say(p, "cancelled", "<red>Teleport cancelled because you moved.");
                    return;
                }
                if (ticks[0] % 20 != 0) return;
                left[0]--;
                if (left[0] <= 0) {
                    abort(p);
                    p.clearTitle();
                    arrive(p, to);
                } else {
                    show(p, left[0], secs);
                }
            }
        }.runTaskTimer(pl, 5L, 5L);
        running.put(p.getUniqueId(), t);
    }

    private static boolean moved(Location a, Location b) {
        return a.getWorld() != b.getWorld() || a.distanceSquared(b) > 0.25;
    }

    void abort(Player p) {
        BukkitTask t = running.remove(p.getUniqueId());
        if (t != null) t.cancel();
    }

    void abortAll() {
        for (BukkitTask t : running.values()) t.cancel();
        running.clear();
    }

    private void show(Player p, int n, int total) {
        String dots = "<#00FF24>" + "●".repeat(Math.max(0, n)) + "<dark_gray>" + "●".repeat(Math.max(0, total - n));
        Component sub = pl.comp("countdown.subtitle", "<panda> <white>Teleporting in <yellow><bold><n>", "<n>", String.valueOf(n), "<dots>", dots);
        p.showTitle(Title.title(Component.empty(), sub,
                Title.Times.times(Duration.ZERO, Duration.ofMillis(1300), Duration.ZERO)));
        if (pl.getConfig().getBoolean("countdown.sounds", true)) {
            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 0.6f, 0.7f + (total - n) * 0.25f);
        }
        if (pl.getConfig().getBoolean("countdown.particles", true)) {
            Location l = p.getLocation();
            for (int i = 0; i < 12; i++) {
                double a = i * Math.PI / 6;
                l.getWorld().spawnParticle(Particle.END_ROD, l.getX() + Math.cos(a) * 0.9, l.getY() + 0.1 + (total - n) * 0.5,
                        l.getZ() + Math.sin(a) * 0.9, 1, 0, 0, 0, 0.01);
            }
        }
    }

    private void arrive(Player p, Location to) {
        p.teleportAsync(to).thenAccept(ok -> Bukkit.getScheduler().runTask(pl, () -> {
            if (!ok || !p.isOnline()) return;
            Location l = p.getLocation();
            if (pl.getConfig().getBoolean("countdown.sounds", true)) {
                p.playSound(l, Sound.ENTITY_ENDERMAN_TELEPORT, 0.7f, 1.2f);
            }
            if (pl.getConfig().getBoolean("countdown.particles", true)) {
                l.getWorld().spawnParticle(Particle.REVERSE_PORTAL, l.getX(), l.getY() + 1, l.getZ(), 40, 0.4, 0.6, 0.4, 0.05);
            }
        }));
    }
    }
