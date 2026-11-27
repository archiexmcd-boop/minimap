package dev.minimap;

import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.IOException;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class MiniMapPlugin extends JavaPlugin implements Listener {
    private final Map<UUID, BossBar> bars = new HashMap<>();
    private final Map<UUID, Integer> lastHash = new HashMap<>();
    private final Set<UUID> off = new HashSet<>();
    private MapRenderer renderer;
    private SkinCache skins;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        try {
            Layout layout = new Layout(getResource("mask.txt"));
            skins = new SkinCache();
            renderer = new MapRenderer(layout, skins,
                    getConfig().getInt("blocks-per-pixel", 2),
                    getConfig().getInt("pixel-advance", 2),
                    getConfig().getInt("shift-from-center", 165),
                    getConfig().getBoolean("show-player-heads", true),
                    getConfig().getBoolean("show-self-marker", true));
        } catch (IOException | RuntimeException e) {
            getLogger().severe("Could not load mask.txt: " + e);
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        getServer().getPluginManager().registerEvents(this, this);
        getCommand("minimap").setExecutor((s, c, l, a) -> {
            if (!(s instanceof Player p)) { s.sendMessage("Players only."); return true; }
            if (off.remove(p.getUniqueId())) p.sendMessage(Component.text("Minimap on."));
            else { off.add(p.getUniqueId()); hide(p); p.sendMessage(Component.text("Minimap off.")); }
            return true;
        });
        long period = Math.max(5, getConfig().getInt("update-ticks", 20));
        getServer().getScheduler().runTaskTimer(this, () -> {
            for (Player p : getServer().getOnlinePlayers()) update(p);
        }, 20L, period);
    }

    @Override
    public void onDisable() {
        for (Player p : getServer().getOnlinePlayers()) hide(p);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        bars.remove(e.getPlayer().getUniqueId());
        lastHash.remove(e.getPlayer().getUniqueId());
        if (skins != null) skins.forget(e.getPlayer().getUniqueId());
    }

    private void update(Player p) {
        if (!p.hasPermission("minimap.use") || off.contains(p.getUniqueId())) return;
        try {
            int[][] px = renderer.sample(p);
            int hash = Arrays.deepHashCode(px);
            BossBar bar = bars.get(p.getUniqueId());
            if (bar != null && lastHash.getOrDefault(p.getUniqueId(), 0) == hash) return; // nothing changed
            lastHash.put(p.getUniqueId(), hash);
            Component title = renderer.build(px);
            if (bar == null) {
                bar = BossBar.bossBar(title, 0f, BossBar.Color.WHITE, BossBar.Overlay.PROGRESS);
                bars.put(p.getUniqueId(), bar);
                p.showBossBar(bar);
            } else {
                bar.name(title);
            }
        } catch (Throwable t) {
            getLogger().warning("Minimap update failed for " + p.getName() + ": " + t);
        }
    }

    private void hide(Player p) {
        BossBar bar = bars.remove(p.getUniqueId());
        lastHash.remove(p.getUniqueId());
        if (bar != null) p.hideBossBar(bar);
    }
}
