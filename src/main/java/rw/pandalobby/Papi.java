package rw.pandalobby;

import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.OfflinePlayer;

/**
 * %pandalobby_kills%  %pandalobby_deaths%  %pandalobby_playtime%  (for the world group the player is in now)
 * %pandalobby_kills_pvp%  %pandalobby_playtime_lobby%  ... (a named group)
 * %pandalobby_group%  (name of the current group)
 */
final class Papi extends PlaceholderExpansion {
    private final PandaLobby pl;
    private final Stats stats;

    Papi(PandaLobby pl, Stats stats) {
        this.pl = pl;
        this.stats = stats;
    }

    @Override
    public String getIdentifier() {
        return "pandalobby";
    }

    @Override
    public String getAuthor() {
        return "PANDA";
    }

    @Override
    public String getVersion() {
        return pl.getDescription().getVersion();
    }

    @Override
    public boolean persist() {
        return true;
    }

    @Override
    public String onRequest(OfflinePlayer p, String params) {
        if (p == null) return "";
        String cur = stats.group(p.getUniqueId());
        if (params.equalsIgnoreCase("group")) return cur == null ? "" : cur;
        String key = params.toLowerCase();
        String group = cur;
        int i = key.indexOf('_');
        if (i > 0) {
            group = key.substring(i + 1);
            key = key.substring(0, i);
        }
        if (group == null) group = "lobby";
        if (!key.equals("kills") && !key.equals("deaths") && !key.equals("playtime")) return null;
        long v = stats.get(p.getUniqueId(), group, key);
        if (key.equals("playtime")) {
            long h = v / 3600, m = (v % 3600) / 60;
            return h > 0 ? h + "h " + m + "m" : m + "m";
        }
        return String.valueOf(v);
    }
}
