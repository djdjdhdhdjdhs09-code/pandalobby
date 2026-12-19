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
        if (w != null || !getConfig().getBoolean("auto-load-worlds", true)) return w
