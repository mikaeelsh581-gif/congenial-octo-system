package com.mikaeel.nickbook.service;

import com.mikaeel.nickbook.NickBookPlugin;
import com.mikaeel.nickbook.hook.LuckPermsHook;
import com.mikaeel.nickbook.hook.TabHook;
import com.mikaeel.nickbook.model.NickProfile;
import com.mikaeel.nickbook.util.ActionBar;
import org.bukkit.ChatColor;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

public final class NickService {
    private static final class NickState {
        volatile String realName;
        volatile String rank;
        volatile String skin;
        volatile String previousSkin;
        volatile String name;
        volatile String previousName;
        volatile String candidate;
        volatile boolean active;
    }

    private final NickBookPlugin plugin;
    private final NickDisguise disguise;
    private final Map<UUID, NickState> cache = new ConcurrentHashMap<UUID, NickState>();

    public NickService(NickBookPlugin plugin, NickDisguise disguise) {
        this.plugin = plugin;
        this.disguise = disguise;
    }

    public void recordRealIdentity(Player player) {
        disguise.snapshotRealIdentity(player);
        NickState st = state(player);
        st.realName = disguise.getRealName(player);
    }

    private NickState state(Player player) {
        UUID uuid = player.getUniqueId();
        NickState existing = cache.get(uuid);
        if (existing != null) {
            return existing;
        }
        String path = "players." + uuid;
        FileConfiguration c = plugin.getConfig();
        String real = disguise.getRealName(player);
        NickState loaded = new NickState();
        loaded.realName = real;
        loaded.rank = c.getString(path + ".rank", "DEFAULT");
        loaded.skin = c.getString(path + ".skin", "normal");
        loaded.previousSkin = c.getString(path + ".previous-skin", "normal");
        loaded.name = c.getString(path + ".name", real);
        loaded.previousName = c.getString(path + ".previous-name", real);
        loaded.candidate = c.getString(path + ".candidate", "");
        loaded.active = c.getBoolean(path + ".active", false);
        cache.put(uuid, loaded);
        return loaded;
    }

    public void handleQuit(Player player) {
        UUID uuid = player.getUniqueId();
        NickState st = cache.get(uuid);
        if (st != null && st.active) {
            // Restore real GameProfile + playersByName synchronously so disconnect cleans up properly.
            disguise.reset(player, false, null);
        }
        disguise.clearCache(uuid);
        cache.remove(uuid);
    }

    public void restoreOnShutdown(Player player) {
        UUID uuid = player.getUniqueId();
        NickState st = cache.get(uuid);
        if (st != null && st.active) {
            disguise.reset(player, false, null);
            TabHook.reset(player, realName(player), plugin.getConfig().getStringList("tab-hidden-lines"));
        }
    }

    public NickProfile get(Player player) {
        NickState st = state(player);
        return new NickProfile(st.rank, st.skin, st.name);
    }

    public String realName(Player player) {
        NickState st = state(player);
        return st.realName != null ? st.realName : disguise.getRealName(player);
    }

    public String findRankKey(String input) {
        if (input == null) {
            return null;
        }
        for (String key : ranks()) {
            if (key.equalsIgnoreCase(input)) {
                return key;
            }
        }
        return null;
    }

    public boolean setRank(Player p, String rankInput) {
        String key = findRankKey(rankInput);
        if (key == null || !plugin.getConfig().isString("ranks." + key)) {
            return false;
        }
        NickState st = state(p);
        st.rank = key;
        plugin.getConfig().set("players." + p.getUniqueId() + ".rank", key);
        plugin.saveConfig();
        if (st.active) {
            applyVisuals(p);
        }
        return true;
    }

    public String setSkin(Player p, String skinInput) {
        NickState st = state(p);
        String chosen = skinInput == null ? "normal" : skinInput.toLowerCase(Locale.ROOT);
        if ("previous".equals(chosen)) {
            chosen = (st.previousSkin != null && !st.previousSkin.isEmpty()) ? st.previousSkin : "normal";
        } else {
            st.previousSkin = st.skin;
            plugin.getConfig().set("players." + p.getUniqueId() + ".previous-skin", st.previousSkin);
        }
        st.skin = chosen;
        plugin.getConfig().set("players." + p.getUniqueId() + ".skin", chosen);
        plugin.saveConfig();
        if (st.active) {
            applyVisuals(p);
        }
        return chosen;
    }

    public String randomName(Player p) {
        List<String> names = new ArrayList<String>(plugin.getConfig().getStringList("random-names"));
        if (names.isEmpty()) {
            names.add("PixelPilot");
        }
        NickState st = state(p);
        String currentName = st.name;
        String currentCandidate = st.candidate;

        List<String> pool = new ArrayList<String>(names);
        if (pool.size() > 1) {
            pool.removeIf(n -> n.equalsIgnoreCase(currentCandidate));
        }
        if (pool.size() > 1) {
            pool.removeIf(n -> n.equalsIgnoreCase(currentName));
        }
        if (pool.isEmpty()) {
            pool = names;
        }

        String value = disguise.sanitizeNick(pool.get(ThreadLocalRandom.current().nextInt(pool.size())));
        st.candidate = value;
        plugin.getConfig().set("players." + p.getUniqueId() + ".candidate", value);
        plugin.saveConfig();
        return value;
    }

    public String candidate(Player p) {
        NickState st = state(p);
        if (st.candidate == null || st.candidate.trim().isEmpty()) {
            return randomName(p);
        }
        return st.candidate;
    }

    public void useCandidate(Player p) {
        NickState st = state(p);
        String chosen = disguise.sanitizeNick(candidate(p));
        if (st.name != null && !st.name.equalsIgnoreCase(chosen)) {
            st.previousName = st.name;
            plugin.getConfig().set("players." + p.getUniqueId() + ".previous-name", st.previousName);
        }
        st.name = chosen;
        plugin.getConfig().set("players." + p.getUniqueId() + ".name", chosen);
        applySilently(p);
    }

    public void reset(Player p) {
        NickState st = state(p);
        st.active = false;
        plugin.getConfig().set("players." + p.getUniqueId() + ".active", false);
        plugin.saveConfig();

        String real = realName(p);
        disguise.reset(p, true, () -> {
            if (!p.isOnline()) {
                return;
            }
            p.setDisplayName(real);
            p.setPlayerListName(null);
            TabHook.reset(p, real, plugin.getConfig().getStringList("tab-hidden-lines"));
            ActionBar.clear(p);
        });
        p.setDisplayName(real);
        p.setPlayerListName(null);
        TabHook.reset(p, real, plugin.getConfig().getStringList("tab-hidden-lines"));
        ActionBar.clear(p);
        p.sendMessage(color("&aNickname reset."));
    }

    public List<String> ranks() {
        ConfigurationSection section = plugin.getConfig().getConfigurationSection("ranks");
        if (section == null) {
            return Collections.emptyList();
        }
        return new ArrayList<String>(section.getKeys(false));
    }

    public void applySilently(Player p) {
        NickState st = state(p);
        st.active = true;
        plugin.getConfig().set("players." + p.getUniqueId() + ".active", true);
        plugin.saveConfig();
        applyVisuals(p);
    }

    public void applyVisuals(Player p) {
        NickState st = state(p);
        String nick = disguise.sanitizeNick(st.name);
        st.name = nick;

        disguise.apply(p, nick, st.skin, () -> {
            if (!p.isOnline() || !isNicked(p)) {
                return;
            }
            applyBukkitNames(p);
            applyTab(p);
            ActionBar.sendNicked(p);
        });

        applyBukkitNames(p);
        applyTab(p);
        ActionBar.sendNicked(p);
    }

    private void applyBukkitNames(Player p) {
        String shown = formattedName(p);
        p.setDisplayName(shown);

        // 1.8.8 tab list entry is capped at 16 characters.
        String list = shown.length() > 16 ? shown.substring(0, 16) : shown;
        if (list.endsWith("\u00A7")) {
            list = list.substring(0, list.length() - 1);
        }
        p.setPlayerListName(list);
    }

    public void applyTab(Player p) {
        if (isNicked(p)) {
            TabHook.apply(
                    p,
                    shownPrefix(p),
                    shownName(p),
                    plugin.getConfig().getBoolean("hide-nametag", false),
                    plugin.getConfig().getStringList("tab-hidden-lines")
            );
        } else {
            TabHook.reset(p, realName(p), plugin.getConfig().getStringList("tab-hidden-lines"));
        }
    }

    public String formattedName(Player p) {
        return shownPrefix(p) + shownName(p);
    }

    public String shownName(Player p) {
        return isNicked(p) ? get(p).name() : realName(p);
    }

    public String shownPrefix(Player p) {
        if (isNicked(p)) {
            return color(plugin.getConfig().getString("ranks." + get(p).rank(), "&7"));
        }
        return color(LuckPermsHook.prefix(p));
    }

    public String shownSuffix(Player p) {
        if (isNicked(p)) {
            return "";
        }
        return color(LuckPermsHook.suffix(p));
    }

    public boolean isNicked(Player p) {
        return state(p).active;
    }

    public String color(String text) {
        if (text == null) {
            return "";
        }
        return ChatColor.translateAlternateColorCodes('&', text);
    }
}
