package rw.pandalobby;

import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.plugin.RegisteredServiceProvider;

import java.lang.reflect.Method;

/** Reads and sets a player's balance through Vault (works with Essentials or any Vault economy). No hard dependency. */
final class Money {
    private final PandaLobby pl;
    private Object eco;
    private Method bal, dep, wd;
    private boolean warned;

    Money(PandaLobby pl) {
        this.pl = pl;
    }

    private boolean ready() {
        if (eco != null) return true;
        try {
            Class<?> c = Class.forName("net.milkbowl.vault.economy.Economy");
            RegisteredServiceProvider<?> reg = Bukkit.getServicesManager().getRegistration(c);
            if (reg == null) return false;
            eco = reg.getProvider();
            bal = c.getMethod("getBalance", OfflinePlayer.class);
            dep = c.getMethod("depositPlayer", OfflinePlayer.class, double.class);
            wd = c.getMethod("withdrawPlayer", OfflinePlayer.class, double.class);
            return true;
        } catch (ReflectiveOperationException | LinkageError e) {
            if (!warned) {
                warned = true;
                pl.getLogger().warning("Vault economy not found, money will not be separated: " + e);
            }
            eco = null;
            return false;
        }
    }

    /** Balance, or null when there is no Vault economy. */
    Double get(OfflinePlayer p) {
        if (!ready()) return null;
        try {
            return ((Number) bal.invoke(eco, p)).doubleValue();
        } catch (ReflectiveOperationException e) {
            return null;
        }
    }

    void set(OfflinePlayer p, double target) {
        Double cur = get(p);
        if (cur == null) return;
        double diff = target - cur;
        try {
            if (diff > 0.0001) dep.invoke(eco, p, diff);
            else if (diff < -0.0001) wd.invoke(eco, p, -diff);
        } catch (ReflectiveOperationException e) {
            pl.getLogger().warning("Could not set the balance of " + p.getName() + ": " + e);
        }
    }
}
