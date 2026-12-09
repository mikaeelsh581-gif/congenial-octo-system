package com.mikaeel.nickbook.command;

import com.mikaeel.nickbook.NickBookPlugin;
import com.mikaeel.nickbook.service.NickService;
import com.mikaeel.nickbook.ui.NickBook;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.util.StringUtil;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

public final class NickCommand implements TabExecutor {
    private static final List<String> SUBCOMMANDS = Arrays.asList("rank", "skin", "name", "reset");
    private static final List<String> SKIN_OPTIONS = Arrays.asList("normal", "alex", "steve", "random", "previous");
    private static final List<String> NAME_OPTIONS = Arrays.asList("random", "previous");

    private final NickBookPlugin plugin;
    private final NickService service;

    public NickCommand(NickBookPlugin plugin, NickService service) {
        this.plugin = plugin;
        this.service = service;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player)) {
            sender.sendMessage("Only players can use /nick.");
            return true;
        }
        Player player = (Player) sender;
        if (!player.hasPermission("nickbook.use")) {
            player.sendMessage(service.color("&cNo permission."));
            return true;
        }
        if (args.length == 0) {
            NickBook.openRank(plugin, player, service);
            return true;
        }

        String sub = args[0].toLowerCase(Locale.ROOT);
        if ("reset".equals(sub)) {
            service.reset(player);
            return true;
        }

        if ("rank".equals(sub)) {
            if (args.length > 1) {
                String rankKey = service.findRankKey(args[1]);
                if (rankKey != null && service.setRank(player, rankKey)) {
                    player.sendMessage(service.color("&aYou set your nick rank to " + rankKey));
                    openNextTick(() -> NickBook.openSkin(plugin, player, service));
                } else {
                    player.sendMessage(service.color("&cInvalid rank. Choose one from the book."));
                    openNextTick(() -> NickBook.openRank(plugin, player, service));
                }
            } else {
                NickBook.openRank(plugin, player, service);
            }
            return true;
        }

        if ("skin".equals(sub)) {
            if (args.length > 1) {
                String savedSkin = service.setSkin(player, args[1]);
                player.sendMessage(service.color("&aYou set your nick skin to " + savedSkin.toUpperCase(Locale.ROOT) + "!"));
                openNextTick(() -> NickBook.openName(plugin, player, service));
            } else {
                NickBook.openSkin(plugin, player, service);
            }
            return true;
        }

        if ("name".equals(sub)) {
            if (args.length > 1 && "random".equalsIgnoreCase(args[1])) {
                player.sendMessage(service.color("&aGenerating a unique random name. Please wait..."));
                openNextTick(() -> NickBook.openRandomName(plugin, player, service));
            } else if (args.length > 1 && "previous".equalsIgnoreCase(args[1])) {
                applyCandidateAndConfirm(player);
            } else {
                NickBook.openName(plugin, player, service);
            }
            return true;
        }

        if ("_use".equals(sub)) {
            applyCandidateAndConfirm(player);
            return true;
        }

        NickBook.openRank(plugin, player, service);
        return true;
    }

    private void applyCandidateAndConfirm(Player player) {
        service.useCandidate(player);
        player.sendMessage(service.color("&aYou are now nicked as " + service.get(player).name() + "!"));
        Bukkit.getScheduler().runTaskLater(plugin, () -> NickBook.openConfirmation(plugin, player, service), 3L);
    }

    // 1-tick delay lets the 1.8.8/1.8.9 client finish closing the clicked book before opening the next one.
    private void openNextTick(Runnable action) {
        Bukkit.getScheduler().runTaskLater(plugin, action, 1L);
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            return StringUtil.copyPartialMatches(args[0], SUBCOMMANDS, new ArrayList<String>());
        }
        if (args.length == 2) {
            if ("rank".equalsIgnoreCase(args[0])) {
                return StringUtil.copyPartialMatches(args[1], service.ranks(), new ArrayList<String>());
            }
            if ("skin".equalsIgnoreCase(args[0])) {
                return StringUtil.copyPartialMatches(args[1], SKIN_OPTIONS, new ArrayList<String>());
            }
            if ("name".equalsIgnoreCase(args[0])) {
                return StringUtil.copyPartialMatches(args[1], NAME_OPTIONS, new ArrayList<String>());
            }
        }
        return Collections.emptyList();
    }
}
