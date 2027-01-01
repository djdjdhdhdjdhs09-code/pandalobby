package rw.pandalobby;

import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickCallback;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.profile.PlayerProfile;
import org.bukkit.profile.PlayerTextures;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.net.URI;
import java.util.List;
import java.util.UUID;

/** The game mode selector item, the join / respawn behaviour and the mode menu (Dialog). */
final class Menu implements Listener {
    private static final ClickCallback.Options ONCE = ClickCallback.Options.builder().uses(1).build();
    private final PandaLobby pl;
    private final Tp tp;
    private final NamespacedKey key;

    Menu(PandaLobby pl, Tp tp) {
        this.pl = pl;
        this.tp = tp;
        this.key = new NamespacedKey(pl, "selector");
    }

    private ItemStack item() {
        Material m = Material.matchMaterial(pl.getConfig().getString("selector.material", "COMPASS"));
        ItemStack st = new ItemStack(m == null ? Material.COMPASS : m);
        ItemMeta meta = st.getItemMeta();
        String tex = pl.getConfig().getString("selector.texture", "");
        if (meta instanceof SkullMeta sk && !tex.isBlank()) {
            try {
                PlayerProfile prof = Bukkit.createPlayerProfile(UUID.nameUUIDFromBytes(tex.getBytes()), "PandaHead");
                PlayerTextures pt = prof.getTextures();
                pt.setSkin(URI.create(tex.trim()).toURL());
                prof.setTextures(pt);
                sk.setOwnerProfile(prof);
            } catch (Exception ex) {
                pl.getLogger().warning("Bad selector.texture URL: " + ex.getMessage());
            }
        }
        meta.displayName(pl.comp("selector.name", "<green>GAME MODES").decoration(TextDecoration.ITALIC, false));
        List<Component> lore = new ArrayList<>();
        for (String s : pl.getConfig().getStringList("selector.lore")) {
            lore.add(PandaLobby.MM.deserialize(s.replace("<panda>", pl.getConfig().getString("panda", ""))).decoration(TextDecoration.ITALIC, false));
        }
        meta.lore(lore);
        meta.getPersistentDataContainer().set(key, PersistentDataType.BYTE, (byte) 1);
        st.setItemMeta(meta);
        return st;
    }

    private boolean isSelector(ItemStack s) {
        return s != null && s.hasItemMeta() && s.getItemMeta().getPersistentDataContainer().has(key, PersistentDataType.BYTE);
    }

    /** The item always sits in its own hotbar slot (selector.slot). Anything that was in that slot moves to the inventory. */
    void give(Player p) {
        int slot = Math.max(0, Math.min(8, pl.getConfig().getInt("selector.slot", 4)));
        int count = 0;
        for (ItemStack s : p.getInventory().getContents()) if (isSelector(s)) count++;
        if (count == 1 && isSelector(p.getInventory().getItem(slot))) return;
        take(p);
        ItemStack old = p.getInventory().getItem(slot);
        p.getInventory().setItem(slot, item());
        if (old != null) {
            for (ItemStack left : p.getInventory().addItem(old).values()) p.getWorld().dropItemNaturally(p.getLocation(), left);
        }
    }

    /** Takes the selector item away (hotbar, inventory, offhand and the cursor). */
    private void take(Player p) {
        for (int i = 0; i < p.getInventory().getSize(); i++) {
            if (isSelector(p.getInventory().getItem(i))) p.getInventory().setItem(i, null);
        }
        if (isSelector(p.getInventory().getItemInOffHand())) p.getInventory().setItemInOffHand(null);
        if (isSelector(p.getItemOnCursor())) p.setItemOnCursor(null);
    }

    /** The item only exists in the worlds listed in selector-worlds (default: the lobby world). */
    private boolean itemWorld(World w) {
        if (pl.getConfig().getBoolean("selector.everywhere", true)) return true;
        List<String> l = pl.getConfig().getStringList("selector-worlds");
        if (l.isEmpty()) {
            String lw = pl.lobbyWorldName();
            return lw != null && lw.equals(w.getName());
        }
        return l.contains(w.getName());
    }

    /** In an item world: give the item. Anywhere else: take it away. */
    private void sync(Player p) {
        if (itemWorld(p.getWorld())) {
            if (pl.getConfig().getBoolean("join.give-item", true)) give(p);
        } else {
            take(p);
        }
    }

    /** Faster walking and running in the lobby (speed.walk in the config, the normal speed is 0.2). */
    private void applySpeed(Player p) {
        if (!pl.getConfig().getBoolean("speed.enabled", true)) return;
        double v = Math.max(0.05, Math.min(1.0, pl.getConfig().getDouble("speed.walk", 0.4)));
        p.setWalkSpeed((float) v);
    }

    @EventHandler
    public void onWorld(PlayerChangedWorldEvent e) {
        sync(e.getPlayer());
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent e) {
        e.getDrops().removeIf(this::isSelector);
    }

    /** The item is locked in its slot: it cannot be moved, swapped, dropped, put in a chest or dragged. You can only hold it and click. */
    @EventHandler(priority = EventPriority.HIGH)
    public void onInv(InventoryClickEvent e) {
        boolean sel = isSelector(e.getCurrentItem()) || isSelector(e.getCursor());
        if (e.getClick() == ClickType.NUMBER_KEY && e.getWhoClicked() instanceof Player pp) {
            sel |= isSelector(pp.getInventory().getItem(e.getHotbarButton()));
        }
        if (e.getClick() == ClickType.SWAP_OFFHAND && e.getWhoClicked() instanceof Player pp) {
            sel |= isSelector(pp.getInventory().getItemInOffHand());
        }
        if (sel) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onDrag(InventoryDragEvent e) {
        if (isSelector(e.getOldCursor())) {
            e.setCancelled(true);
            return;
        }
        for (ItemStack s : e.getNewItems().values()) {
            if (isSelector(s)) {
                e.setCancelled(true);
                return;
            }
        }
    }

    /** F key (swap with the off hand) does nothing with the item. */
    @EventHandler(priority = EventPriority.HIGH)
    public void onSwapHands(PlayerSwapHandItemsEvent e) {
        if (isSelector(e.getMainHandItem()) || isSelector(e.getOffHandItem())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        if (pl.getConfig().getBoolean("join.teleport", true)) {
            Location l = pl.lobby();
            if (l != null) p.teleportAsync(l);
        }
        // after the teleport: item in the lobby world, no item anywhere else
        applySpeed(p);
        Bukkit.getScheduler().runTaskLater(pl, () -> {
            if (p.isOnline()) sync(p);
        }, 20L);
    }

    /** The point set with /setmode for the world where the player is (null = this world has no mode point). */
    private Location modeRespawn(World w) {
        ConfigurationSection modes = pl.getConfig().getConfigurationSection("modes");
        if (modes == null) return null;
        for (String k : modes.getKeys(false)) {
            Location l = pl.modeLoc(k);
            if (l != null && l.getWorld().equals(w)) return l;
        }
        return null;
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onRespawn(PlayerRespawnEvent e) {
        Player p = e.getPlayer();
        // died in a world of a game mode that has a /setmode point: come back at that point
        Location modePoint = modeRespawn(p.getWorld());
        if (modePoint != null) {
            e.setRespawnLocation(modePoint);
        } else if (pl.getConfig().getBoolean("join.respawn-at-lobby", true)) {
            Location l = pl.lobby();
            if (l != null) e.setRespawnLocation(l);
        }
        Bukkit.getScheduler().runTaskLater(pl, () -> {
            if (p.isOnline()) {
                sync(p);
                applySpeed(p);
            }
        }, 2L);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        tp.abort(e.getPlayer());
        if (pl.getConfig().getBoolean("speed.enabled", true)) e.getPlayer().setWalkSpeed(0.2f);
    }

    /** The selector head can never be placed as a block, not even by an owner (placing it would use it up). */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onPlace(BlockPlaceEvent e) {
        if (isSelector(e.getItemInHand())) e.setCancelled(true);
    }

    @EventHandler
    public void onDrop(PlayerDropItemEvent e) {
        if (isSelector(e.getItemDrop().getItemStack())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onClick(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND || e.getAction() == Action.PHYSICAL) return;
        if (!isSelector(e.getItem())) return;
        e.setCancelled(true);
        if (e.getAction() != Action.LEFT_CLICK_BLOCK) open(e.getPlayer());
    }

    private void open(Player p) {
        List<ActionButton> buttons = new ArrayList<>();
        ConfigurationSection modes = pl.getConfig().getConfigurationSection("modes");
        if (modes != null) {
            for (String k : modes.getKeys(false)) {
                ConfigurationSection m = modes.getConfigurationSection(k);
                if (m == null) continue;
                String tip = m.getString("tooltip", "");
                Component tipText = tip.isBlank() ? null : pl.comp("modes." + k + ".tooltip", "");
                buttons.add(ActionButton.create(pl.comp("modes." + k + ".button", k), tipText, 220,
                        DialogAction.customClick((view, audience) -> Bukkit.getScheduler().runTask(pl, () -> choose(p, k, m)), ONCE)));
            }
        }
        if (buttons.isEmpty()) {
            pl.say(p, "no-modes", "<red>No game modes are set.");
            return;
        }
        List<DialogBody> body = new ArrayList<>();
        for (String s : pl.getConfig().getStringList("menu.body")) {
            body.add(DialogBody.plainMessage(PandaLobby.MM.deserialize(s.replace("<panda>", pl.getConfig().getString("panda", "")))));
        }
        ActionButton close = ActionButton.create(pl.comp("menu.close-button", "<gray>Close"), null, 220, null);
        p.showDialog(Dialog.create(f -> f.empty()
                .base(DialogBase.builder(pl.comp("menu.title", "<green>PANDA MC")).canCloseWithEscape(true).body(body).build())
                .type(DialogType.multiAction(buttons, close, 1))));
    }

    private void choose(Player p, String k, ConfigurationSection m) {
        // a mode with "server:" is another server of the proxy: same as typing /server <name>
        if (pl.connect(p, k)) return;
        // a point set in game with /setmode <mode> wins over the config
        Location saved = pl.modeLoc(k);
        if (saved != null) {
            int s0 = p.hasPermission("pandalobby.instant") ? 0 : Math.max(0, pl.getConfig().getInt("menu.teleport-seconds", 3));
            tp.go(p, saved, s0);
            return;
        }
        String wn = m.getString("world", k);
        World w = pl.world(wn);
        if (w == null) {
            pl.say(p, "world-missing", "<red>The world <white><world></white> is not ready yet.", "<world>", wn);
            return;
        }
        Location to = w.getSpawnLocation().add(0.5, 0, 0.5);
        String loc = m.getString("location");
        if (loc != null) {
            String[] a = loc.trim().split("\\s+");
            try {
                to = new Location(w, Double.parseDouble(a[0]), Double.parseDouble(a[1]), Double.parseDouble(a[2]),
                        a.length > 3 ? Float.parseFloat(a[3]) : 0f, a.length > 4 ? Float.parseFloat(a[4]) : 0f);
            } catch (RuntimeException ignored) {
                // bad location text: stay with the world spawn
            }
        }
        int secs = p.hasPermission("pandalobby.instant") ? 0 : Math.max(0, pl.getConfig().getInt("menu.teleport-seconds", 3));
        tp.go(p, to, secs);
    }
}
