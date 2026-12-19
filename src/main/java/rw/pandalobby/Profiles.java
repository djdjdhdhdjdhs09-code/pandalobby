package rw.pandalobby;

import org.bukkit.GameMode;
import org.bukkit.World;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Every world group (lobby, pvp, default ...) is like its own server for the player's own stuff:
 * inventory, ender chest, XP, health, hunger, effects, gamemode and money are saved when the player
 * leaves a group and loaded when the player comes back. A group the player has never visited starts empty.
 */
final class Profiles implements Listener {
    private final PandaLobby pl;
    private final File dir;
    private final Money money;

    Profiles(PandaLobby pl) {
        this.pl = pl;
        this.money = new Money(pl);
        this.dir = new File(pl.getDataFolder(), "profiles");
        dir.mkdirs();
    }

    private String group(World w) {
        return pl.group(w);
    }

    /** LOW = runs before the selector item code in Menu, so that item is given after the new inventory is loaded. */
    @EventHandler(priority = EventPriority.LOW)
    public void onWorld(PlayerChangedWorldEvent e) {
        if (!pl.getConfig().getBoolean("profiles.enabled", true)) return;
        Player p = e.getPlayer();
        String from = group(e.getFrom());
        String to = group(p.getWorld());
        if (from.equals(to)) return;
        if (!save(p, from)) {
            // never wipe a player when the old state could not be saved
            pl.getLogger().warning("Could not save the " + from + " profile of " + p.getName() + ", keeping the current inventory.");
            return;
        }
        if (!load(p, to)) fresh(p);
    }

    private File file(Player p) {
        return new File(dir, p.getUniqueId() + ".yml");
    }

    private boolean save(Player p, String group) {
        File f = file(p);
        YamlConfiguration y = YamlConfiguration.loadConfiguration(f);
        String b = "g." + group + ".";
        y.set(b + "inv", Arrays.asList(p.getInventory().getContents()));
        y.set(b + "ender", Arrays.asList(p.getEnderChest().getContents()));
        y.set(b + "level", p.getLevel());
        y.set(b + "exp", (double) p.getExp());
        y.set(b + "health", p.getHealth());
        y.set(b + "food", p.getFoodLevel());
        y.set(b + "sat", (double) p.getSaturation());
        y.set(b + "mode", p.getGameMode().name());
        y.set(b + "effects", new ArrayList<>(p.getActivePotionEffects()));
        if (pl.getConfig().getBoolean("profiles.money", true)) {
            Double m = money.get(p);
            if (m != null) y.set(b + "money", m);
        }
        try {
            y.save(f);
            return true;
        } catch (IOException ex) {
            pl.getLogger().warning("Could not write " + f.getName() + ": " + ex.getMessage());
            return false;
        }
    }

    private boolean load(Player p, String group) {
        File f = file(p);
        if (!f.exists()) return false;
        YamlConfiguration y = YamlConfiguration.loadConfiguration(f);
        String b = "g." + group + ".";
        if (!y.contains(b + "inv")) return false;
        fill(p.getInventory(), y.getList(b + "inv"));
        fill(p.getEnderChest(), y.getList(b + "ender"));
        clearEffects(p);
        p.setLevel(y.getInt(b + "level", 0));
        p.setExp((float) Math.max(0, Math.min(0.999, y.getDouble(b + "exp", 0))));
        p.setFoodLevel(y.getInt(b + "food", 20));
        p.setSaturation((float) y.getDouble(b + "sat", 5));
        try {
            p.setHealth(Math.max(1.0, y.getDouble(b + "health", 20)));
        } catch (IllegalArgumentException ignored) {
            // more than the max health: keep what the server set
        }
        try {
            p.setGameMode(GameMode.valueOf(y.getString(b + "mode", "SURVIVAL")));
        } catch (IllegalArgumentException ignored) {
            p.setGameMode(GameMode.SURVIVAL);
        }
        if (pl.getConfig().getBoolean("profiles.money", true) && y.contains(b + "money")) money.set(p, y.getDouble(b + "money"));
        List<?> eff = y.getList(b + "effects");
        if (eff != null) for (Object o : eff) if (o instanceof PotionEffect pe) p.addPotionEffect(pe);
        return true;
    }

    private static void fill(Inventory inv, List<?> list) {
        ItemStack[] arr = new ItemStack[inv.getSize()];
        if (list != null) {
            for (int i = 0; i < Math.min(arr.length, list.size()); i++) {
                arr[i] = list.get(i) instanceof ItemStack s ? s : null;
            }
        }
        inv.setContents(arr);
    }

    private static void clearEffects(Player p) {
        for (PotionEffect pe : new ArrayList<>(p.getActivePotionEffects())) p.removePotionEffect(pe.getType());
    }

    /** A group the player has never visited: like joining a brand new server. */
    private void fresh(Player p) {
        p.getInventory().clear();
        p.getEnderChest().clear();
        clearEffects(p);
        p.setLevel(0);
        p.setExp(0f);
        p.setFoodLevel(20);
        p.setSaturation(5f);
        p.setFireTicks(0);
        p.setFallDistance(0f);
        if (pl.getConfig().getBoolean("profiles.money", true)) money.set(p, pl.getConfig().getDouble("profiles.start-money", 0));
        try {
            p.setHealth(20.0);
        } catch (IllegalArgumentException ignored) {
            // max health below 20: keep it
        }
        try {
            p.setGameMode(GameMode.valueOf(pl.getConfig().getString("profiles.new-gamemode", "SURVIVAL").toUpperCase()));
        } catch (IllegalArgumentException ignored) {
            p.setGameMode(GameMode.SURVIVAL);
        }
    }
}
