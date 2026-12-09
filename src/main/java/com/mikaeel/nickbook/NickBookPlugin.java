package com.mikaeel.nickbook;

import com.mikaeel.nickbook.command.NickCommand;
import com.mikaeel.nickbook.hook.PapiHook;
import com.mikaeel.nickbook.hook.TabHook;
import com.mikaeel.nickbook.listener.NickListener;
import com.mikaeel.nickbook.service.NickDisguise;
import com.mikaeel.nickbook.service.NickService;
import com.mikaeel.nickbook.util.ActionBar;
import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

public final class NickBookPlugin extends JavaPlugin {
    private NickDisguise nickDisguise;
    private NickService nickService;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        nickDisguise = new NickDisguise(this);
        nickService = new NickService(this, nickDisguise);

        PluginCommand nickCmd = getCommand("nick");
        if (nickCmd != null) {
            NickCommand command = new NickCommand(this, nickService);
            nickCmd.setExecutor(command);
            nickCmd.setTabCompleter(command);
        } else {
            getLogger().severe("Command 'nick' is missing from plugin.yml!");
        }

        getServer().getPluginManager().registerEvents(new NickListener(this, nickService), this);

        if (Bukkit.getPluginManager().getPlugin("PlaceholderAPI") != null) {
            try {
                if (PapiHook.register(this)) {
                    getLogger().info("Hooked into PlaceholderAPI (%nickbook_...% placeholders).");
                }
            } catch (Throwable t) {
                getLogger().warning("PlaceholderAPI hook failed: " + t.getMessage());
            }
        } else {
            getLogger().warning("PlaceholderAPI not found: LPC and placeholder configs cannot show nicks.");
        }

        // Hook into TAB if installed (retry once on tick 1 in case TAB initializes late).
        if (!TabHook.init(this, nickService) && Bukkit.getPluginManager().getPlugin("TAB") != null) {
            Bukkit.getScheduler().runTask(this, () -> {
                if (TabHook.init(this, nickService)) {
                    reapplyOnlinePlayers();
                }
            });
        }

        // Snapshot and re-apply to any online players (e.g. after /reload).
        for (Player player : Bukkit.getOnlinePlayers()) {
            nickService.recordRealIdentity(player);
        }
        reapplyOnlinePlayers();

        // Action bar ticker: &fYou are currently &cNICKED
        Bukkit.getScheduler().runTaskTimer(this, () -> {
            for (Player player : Bukkit.getOnlinePlayers()) {
                if (nickService.isNicked(player)) {
                    ActionBar.sendNicked(player);
                }
            }
        }, 20L, 40L);
    }

    @Override
    public void onDisable() {
        if (nickService != null) {
            for (Player player : Bukkit.getOnlinePlayers()) {
                nickService.restoreOnShutdown(player);
            }
        }
    }

    private void reapplyOnlinePlayers() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (nickService.isNicked(player)) {
                nickService.applySilently(player);
            }
        }
    }

    public NickService getNickService() {
        return nickService;
    }

    public NickDisguise getNickDisguise() {
        return nickDisguise;
    }
}
