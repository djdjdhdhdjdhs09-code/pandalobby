package rw.pandalobby;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;

public final class PandaLobby extends JavaPlugin implements CommandExecutor {
    static final MiniMessage MM = MiniMessage.miniMessage();
    private File dataFile;
    private YamlConfiguration data;
    private Tp tp;
    private Menu menu;
    private Stats stats;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        dataFile = new File(getDataFolder(), "data.yml");
        data = YamlConfiguration.loadConfiguration(dataFile);
        tp = new Tp(this);
        menu = new Menu(this, tp);
        getServer().getPluginManager().registerEvents(menu, this);
        getServer().getPluginManager().registerEvents(new Protect(this), this);
        getServer().getPluginManager().registerEvents(new Rules(this), this);
        getServer().getPluginManager().registerEvents(new Welcome(this), this);
        getServer().getPluginManager().registerEvents(new Profiles(this), this);
        stats = new Stats(this);
        getServer().getPluginManager().registerEvents(stats, this);
        if (getServer().getPluginManager().getPlugin("PlaceholderAPI") != null) new Papi(this, stats).register();
        for (String c : new String[]{"lobby", "setlobby", "pandalobby"}) getCommand(c).setExecutor(this);
    }

    @Override
    public void onDisable() {
        if (tp != null) tp.abortAll();
        if (stats != null) stats.flushAll();
    }

    /** Text from the config with <panda> replaced and extra pairs (tag, value) replaced. */
    String str(String path, String def, String... kv) {
        String s = getConfig().getString(path, def).replace("<panda>", getConfig().getString("panda", ""));
        for (int i = 0; i + 1 < kv.length; i += 2) s = s.replace(kv[i], kv[i + 1]);
        return s;
    }

    Component comp(String path, String def, String... kv) {
        return MM.deserialize(str(path, def, kv));
    }

    void say(CommandSender s, String key, String def, String... kv) {
        s.sendMessage(MM.deserialize(str("messages.prefix", "") + str("messages." + key, def, kv)));
    }

    /** Gets a world, loading it from its folder if needed (only when the folder exists). */
    World world(String name) {
        World w = Bukkit.getWorld(name);
        if (w != null || !getConfig().getBoolean("auto-load-worlds", true)) return w;
        if (!new File(Bukkit.getWorldContainer(), name).isDirectory()) return null;
        try {
            return new WorldCreator(name).createWorld();
        } catch (RuntimeException e) {
            getLogger().warning("Could not load world " + name + ": " + e.getMessage());
            return null;
        }
    }

    /** World group of a world (profiles.groups in the config). The lobby world is "lobby", anything else "default". */
    String group(World w) {
        ConfigurationSection g = getConfig().getConfigurationSection("profiles.groups");
        if (g != null) {
            for (String k : g.getKeys(false)) if (g.getStringList(k).contains(w.getName())) return k;
        }
        String lw = lobbyWorldName();
        if (lw != null && lw.equals(w.getName())) return "lobby";
        return "default";
    }

    String lobbyWorldName() {
        return data.getString("lobby.world");
    }

    Location lobby() {
        String wn = data.getString("lobby.world");
        if (wn == null) return null;
        World w = world(wn);
        if (w == null) return null;
        return new Location(w, data.getDouble("lobby.x"), data.getDouble("lobby.y"), data.getDouble("lobby.z"),
                (float) data.getDouble("lobby.yaw"), (float) data.getDouble("lobby.pitch"));
    }

    private void setLobby(Location l) {
        data.set("lobby.world", l.getWorld().getName());
        data.set("lobby.x", l.getX());
        data.set("lobby.y", l.getY());
        data.set("lobby.z", l.getZ());
        data.set("lobby.yaw", (double) l.getYaw());
        data.set("lobby.pitch", (double) l.getPitch());
        try {
            data.save(dataFile);
        } catch (IOException e) {
            getLogger().warning("Could not save data.yml: " + e.getMessage());
        }
    }

    @Override
    public boolean onCommand(CommandSender s, Command c, String label, String[] a) {
        String n = c.getName();
        if (n.equals("lobby")) {
            if (!(s instanceof Player p)) return true;
            Location l = lobby();
            if (l == null) {
                say(p, "lobby-not-set", "<red>The lobby is not set yet.");
                return true;
            }
            int secs = p.hasPermission("pandalobby.instant") ? 0 : Math.max(0, getConfig().getInt("countdown.seconds", 3));
            tp.go(p, l, secs);
            return true;
        }
        if (!s.hasPermission("pandalobby.admin")) {
            say(s, "no-permission", "<red>You do not have permission.");
            return true;
        }
        if (n.equals("setlobby")) {
            if (s instanceof Player p) {
                setLobby(p.getLocation());
                say(p, "lobby-set", "<green>Lobby set.");
            }
            return true;
        }
        String sub = a.length == 0 ? "" : a[0].toLowerCase();
        if (sub.equals("reload")) {
            reloadConfig();
            data = YamlConfiguration.loadConfiguration(dataFile);
            say(s, "reloaded", "<green>Reloaded.");
        } else if (sub.equals("give")) {
            Player t = a.length > 1 ? Bukkit.getPlayerExact(a[1]) : (s instanceof Player p ? p : null);
            if (t != null) {
                menu.give(t);
                say(s, "given", "<green>Given.");
            }
        } else {
            s.sendMessage(Component.text("/pandalobby <reload|give [player]>"));
        }
        return true;
    }
}
