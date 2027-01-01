package rw.pandalobby;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.TabExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

public final class PandaLobby extends JavaPlugin implements CommandExecutor, TabExecutor, Listener {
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
        getServer().getPluginManager().registerEvents(this, this);
        getServer().getMessenger().registerOutgoingPluginChannel(this, "BungeeCord");
        for (String c : new String[]{"lobby", "setlobby", "pandalobby", "setmode", "set"}) {
            getCommand(c).setExecutor(this);
            getCommand(c).setTabCompleter(this);
        }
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

    private void saveData() {
        try {
            data.save(dataFile);
        } catch (IOException e) {
            getLogger().warning("Could not save data.yml: " + e.getMessage());
        }
    }

    private void setLobby(Location l) {
        data.set("lobby.world", l.getWorld().getName());
        data.set("lobby.x", l.getX());
        data.set("lobby.y", l.getY());
        data.set("lobby.z", l.getZ());
        data.set("lobby.yaw", (double) l.getYaw());
        data.set("lobby.pitch", (double) l.getPitch());
        saveData();
    }

    /** The point set with /setmode <mode> (null = not set: the world spawn / config location is used). */
    Location modeLoc(String key) {
        String wn = data.getString("modes." + key + ".world");
        if (wn == null) return null;
        World w = world(wn);
        if (w == null) return null;
        String b = "modes." + key + ".";
        return new Location(w, data.getDouble(b + "x"), data.getDouble(b + "y"), data.getDouble(b + "z"),
                (float) data.getDouble(b + "yaw"), (float) data.getDouble(b + "pitch"));
    }

    private void setMode(String key, Location l) {
        String b = "modes." + key + ".";
        data.set(b + "world", l.getWorld().getName());
        data.set(b + "x", l.getX());
        data.set(b + "y", l.getY());
        data.set(b + "z", l.getZ());
        data.set(b + "yaw", (double) l.getYaw());
        data.set(b + "pitch", (double) l.getPitch());
        saveData();
    }

    /** A game mode with "server:" in the config is a server of the proxy: the player is sent there (same as /server <name>). */
    boolean connect(Player p, String key) {
        String srv = getConfig().getString("modes." + key + ".server", "");
        if (srv == null || srv.isBlank()) return false;
        try {
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            DataOutputStream out = new DataOutputStream(b);
            out.writeUTF("Connect");
            out.writeUTF(srv.trim());
            p.sendPluginMessage(this, "BungeeCord", b.toByteArray());
        } catch (IOException e) {
            getLogger().warning("Could not send " + p.getName() + " to " + srv + ": " + e.getMessage());
        }
        return true;
    }

    /** Mode key for a typed name ("practice" = the pvp mode). Null = unknown. */
    String modeKey(String name) {
        String n = name.toLowerCase();
        ConfigurationSection modes = getConfig().getConfigurationSection("modes");
        if (modes == null) return null;
        if (modes.contains(n)) return n;
        if (n.equals("practice") && modes.contains("pvp")) return "pvp";
        return null;
    }

    /** A player types only /practice or /economy: if that point is set, count down and teleport there. */
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onPlayerCommand(PlayerCommandPreprocessEvent e) {
        String m = e.getMessage().trim().toLowerCase();
        if (!m.equals("/practice") && !m.equals("/economy")) return;
        String k = modeKey(m.substring(1));
        if (k == null) return;
        if (connect(e.getPlayer(), k)) {
            e.setCancelled(true);
            return;
        }
        Location l = modeLoc(k);
        if (l == null) return; // not set: leave the command to the other plugin
        e.setCancelled(true);
        Player p = e.getPlayer();
        int secs = p.hasPermission("pandalobby.instant") ? 0 : Math.max(0, getConfig().getInt("menu.teleport-seconds", 3));
        tp.go(p, l, secs);
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command c, String label, String[] a) {
        List<String> out = new ArrayList<>();
        if (!s.hasPermission("pandalobby.admin")) return out;
        if ((c.getName().equals("setmode") || c.getName().equals("set")) && a.length == 1) {
            ConfigurationSection modes = getConfig().getConfigurationSection("modes");
            if (modes != null) {
                List<String> all = new ArrayList<>(modes.getKeys(false));
                if (all.contains("pvp")) all.add("practice");
                for (String k : all) if (k.startsWith(a[0].toLowerCase())) out.add(k);
            }
        } else if (c.getName().equals("pandalobby") && a.length == 1) {
            for (String k : List.of("reload", "give")) if (k.startsWith(a[0].toLowerCase())) out.add(k);
        }
        return out;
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
        if (n.equals("setmode") || n.equals("set")) {
            if (!(s instanceof Player p)) return true;
            ConfigurationSection modes = getConfig().getConfigurationSection("modes");
            String k = a.length > 0 ? modeKey(a[0]) : null;
            if (modes == null || k == null) {
                String all = modes == null ? "" : String.join(", ", modes.getKeys(false));
                say(p, "mode-unknown", "<red>Use <white>/set <modes>", "<modes>", all);
                return true;
            }
            setMode(k, p.getLocation());
            say(p, "mode-set", "<green>The spawn of <white><mode></white> is set to your position.", "<mode>", k);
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
