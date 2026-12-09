package com.mikaeel.nickbook.listener;

import com.mikaeel.nickbook.NickBookPlugin;
import com.mikaeel.nickbook.service.NickService;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

public final class NickListener implements Listener {
    private final NickBookPlugin plugin;
    private final NickService service;

    public NickListener(NickBookPlugin plugin, NickService service) {
        this.plugin = plugin;
        this.service = service;
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onJoin(PlayerJoinEvent e) {
        Player player = e.getPlayer();
        // Always capture the real username and original skin before any disguise runs.
        service.recordRealIdentity(player);

        if (service.isNicked(player)) {
            // Delay 3 ticks so join packets finish before GameProfile swap + TAB sync.
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (player.isOnline() && service.isNicked(player)) {
                    service.applySilently(player);
                }
            }, 3L);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onQuit(PlayerQuitEvent e) {
        service.handleQuit(e.getPlayer());
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onChat(AsyncPlayerChatEvent e) {
        if (Bukkit.getPluginManager().isPluginEnabled("LPC")) {
            return;
        }
        if (!plugin.getConfig().getBoolean("fallback-chat-format", true)) {
            return;
        }
        String prefix = service.shownPrefix(e.getPlayer()).replace("%", "%%");
        String name = service.shownName(e.getPlayer()).replace("%", "%%");
        String suffix = service.shownSuffix(e.getPlayer()).replace("%", "%%");
        e.setFormat(prefix + name + suffix + "\u00A7f: %2$s");
    }
}
