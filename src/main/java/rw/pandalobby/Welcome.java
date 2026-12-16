package rw.pandalobby;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;

import java.time.Duration;

/** A big welcome Title with sounds and a firework-like particle show when a player joins. No damage, no entities. */
final class Welcome implements Listener {
    private final PandaLobby pl;

    Welcome(PandaLobby pl) {
        this.pl = pl;
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        if (!pl.getConfig().getBoolean("welcome.enabled", true)) return;
        Player p = e.getPlayer();
        long delay = Math.max(1, pl.getConfig().getLong("welcome.delay-ticks", 35L));
        Bukkit.getScheduler().runTaskLater(pl, () -> {
            if (p.isOnline()) show(p);
        }, delay);
    }

    private Component text(String path, String def, Player p) {
        return pl.comp(path, def, "<player>", p.getName());
    }

    private void show(Player p) {
        var c = pl.getConfig();
        Title t = Title.title(
                text("welcome.title", "<panda> <green><bold>PANDA MC", p),
                text("welcome.subtitle", "<white>Welcome <green><player>", p),
                Title.Times.times(
                        Duration.ofMillis(c.getLong("welcome.fade-in-ms", 500)),
                        Duration.ofMillis(c.getLong("welcome.stay-ms", 2800)),
                        Duration.ofMillis(c.getLong("welcome.fade-out-ms", 800))));
        p.showTitle(t);
        for (String s : c.getStringList("welcome.sounds")) {
            String[] a = s.trim().split("\\s+");
            if (a.length == 0 || a[0].isEmpty()) continue;
            try {
                p.playSound(p.getLocation(), a[0], a.length > 1 ? Float.parseFloat(a[1]) : 1f, a.length > 2 ? Float.parseFloat(a[2]) : 1f);
            } catch (RuntimeException ignored) {
                // bad sound line: skip it
            }
        }
        if (c.getBoolean("welcome.particles", true)) burst(p);
    }

    /** Three small firework-style bursts around the player (only particles, nothing explodes). */
    private void burst(Player p) {
        for (int i = 0; i < 3; i++) {
            final int n = i;
            Bukkit.getScheduler().runTaskLater(pl, () -> {
                if (!p.isOnline()) return;
                Location l = p.getLocation().add(0, 1.2 + n * 0.3, 0);
                p.getWorld().spawnParticle(Particle.FIREWORK, l, 45, 0.9, 0.7, 0.9, 0.12);
                p.getWorld().spawnParticle(Particle.END_ROD, l, 25, 0.8, 0.8, 0.8, 0.06);
                p.playSound(l, "entity.firework_rocket.twinkle", 0.7f, 1.0f + n * 0.15f);
            }, 6L * i);
        }
    }
}
