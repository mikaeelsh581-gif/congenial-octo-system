package com.mikaeel.nickbook.hook;

import com.mikaeel.nickbook.NickBookPlugin;
import com.mikaeel.nickbook.service.NickService;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Zero-dependency reflection hook into NEZNAMY TAB API (v4/v5/v6).
 * Syncs profile name changes, updates tablist prefix/name/suffix, updates nametag prefix/suffix,
 * clears UnlimitedNameTag extra subtitle lines (belowname/abovename/subtitle), and optionally hides nametags.
 */
public final class TabHook {
    private static boolean available;
    private static boolean eventsRegistered;

    private static Method getInstance;
    private static Method getPlayerByUuid;
    private static Method getTabListFormatManager;
    private static Method getNameTagManager;
    private static Class<?> tabPlayerClass;

    private TabHook() {}

    public static synchronized boolean init(NickBookPlugin plugin, NickService service) {
        if (available && eventsRegistered) {
            return true;
        }
        if (Bukkit.getPluginManager().getPlugin("TAB") == null) {
            return false;
        }
        try {
            Class<?> tabApiClass = Class.forName("me.neznamy.tab.api.TabAPI");
            tabPlayerClass = Class.forName("me.neznamy.tab.api.TabPlayer");
            getInstance = tabApiClass.getMethod("getInstance");
            getPlayerByUuid = tabApiClass.getMethod("getPlayer", UUID.class);
            getTabListFormatManager = tabApiClass.getMethod("getTabListFormatManager");
            getNameTagManager = tabApiClass.getMethod("getNameTagManager");

            Object api = getInstance.invoke(null);
            if (api == null) {
                return false;
            }

            available = true;
            if (!eventsRegistered) {
                registerEvents(plugin, service, api);
                eventsRegistered = true;
            }
            plugin.getLogger().info("Hooked into TAB API (tablist, nametag, profile sync, and subtitle clearing enabled).");
            return true;
        } catch (Throwable t) {
            plugin.getLogger().warning("TAB API hook could not initialize (" + t.getClass().getSimpleName() + ": " + t.getMessage() + "). You can still use %nickbook_...% placeholders in TAB.");
            return false;
        }
    }

    public static void apply(Player player, String prefix, String nick, boolean hideNametag, List<String> hiddenLines) {
        if (!available || player == null) {
            return;
        }
        try {
            Object api = getInstance.invoke(null);
            if (api == null) {
                return;
            }
            Object tabPlayer = getPlayerByUuid.invoke(api, player.getUniqueId());
            if (tabPlayer == null) {
                return;
            }

            // Tell TAB the player's GameProfile name changed (supported on TAB v4/v5/v6).
            invokeOptional(tabPlayer, "setExpectedProfileName", new Class<?>[]{String.class}, new Object[]{nick});

            Object tabManager = getTabListFormatManager.invoke(api);
            if (tabManager != null) {
                invokeSetter(tabManager, "setPrefix", tabPlayer, prefix);
                invokeSetter(tabManager, "setName", tabPlayer, nick);
                invokeSetter(tabManager, "setSuffix", tabPlayer, "");
            }

            Object tagManager = getNameTagManager.invoke(api);
            if (tagManager != null) {
                invokeSetter(tagManager, "setPrefix", tabPlayer, prefix);
                invokeSetter(tagManager, "setSuffix", tabPlayer, "");

                // UnlimitedNameTagManager (TAB 4.x) custom nametag + subtitle lines.
                invokeOptional(tagManager, "setName", new Class<?>[]{tabPlayerClass, String.class}, new Object[]{tabPlayer, nick});
                if (hiddenLines != null) {
                    for (String line : hiddenLines) {
                        if (line != null && !line.trim().isEmpty()) {
                            invokeOptional(tagManager, "setLine", new Class<?>[]{tabPlayerClass, String.class, String.class}, new Object[]{tabPlayer, line.trim(), ""});
                        }
                    }
                }

                if (hideNametag) {
                    invokeOptional(tagManager, "hideNameTag", new Class<?>[]{tabPlayerClass}, new Object[]{tabPlayer});
                } else {
                    invokeOptional(tagManager, "showNameTag", new Class<?>[]{tabPlayerClass}, new Object[]{tabPlayer});
                }
            }
        } catch (Throwable ignored) {
            // Keep server safe if TAB is mid-reload.
        }
    }

    public static void reset(Player player, String realName, List<String> hiddenLines) {
        if (!available || player == null) {
            return;
        }
        try {
            Object api = getInstance.invoke(null);
            if (api == null) {
                return;
            }
            Object tabPlayer = getPlayerByUuid.invoke(api, player.getUniqueId());
            if (tabPlayer == null) {
                return;
            }

            if (realName != null && !realName.isEmpty()) {
                invokeOptional(tabPlayer, "setExpectedProfileName", new Class<?>[]{String.class}, new Object[]{realName});
            }

            Object tabManager = getTabListFormatManager.invoke(api);
            if (tabManager != null) {
                invokeSetter(tabManager, "setPrefix", tabPlayer, null);
                invokeSetter(tabManager, "setName", tabPlayer, null);
                invokeSetter(tabManager, "setSuffix", tabPlayer, null);
            }

            Object tagManager = getNameTagManager.invoke(api);
            if (tagManager != null) {
                invokeSetter(tagManager, "setPrefix", tabPlayer, null);
                invokeSetter(tagManager, "setSuffix", tabPlayer, null);
                invokeOptional(tagManager, "setName", new Class<?>[]{tabPlayerClass, String.class}, new Object[]{tabPlayer, null});
                if (hiddenLines != null) {
                    for (String line : hiddenLines) {
                        if (line != null && !line.trim().isEmpty()) {
                            invokeOptional(tagManager, "setLine", new Class<?>[]{tabPlayerClass, String.class, String.class}, new Object[]{tabPlayer, line.trim(), null});
                        }
                    }
                }
                invokeOptional(tagManager, "showNameTag", new Class<?>[]{tabPlayerClass}, new Object[]{tabPlayer});
            }
        } catch (Throwable ignored) {
            // Keep server safe if TAB is mid-reload.
        }
    }

    private static void invokeSetter(Object manager, String methodName, Object tabPlayer, String value) throws Exception {
        Method method = manager.getClass().getMethod(methodName, tabPlayerClass, String.class);
        method.invoke(manager, tabPlayer, value);
    }

    private static void invokeOptional(Object target, String methodName, Class<?>[] paramTypes, Object[] args) {
        try {
            Method method = target.getClass().getMethod(methodName, paramTypes);
            method.invoke(target, args);
        } catch (Throwable ignored) {
            // Optional API method not present in this TAB version.
        }
    }

    private static void registerEvents(NickBookPlugin plugin, NickService service, Object api) {
        try {
            Object eventBus = api.getClass().getMethod("getEventBus").invoke(api);
            if (eventBus == null) {
                return;
            }

            // Re-apply when TAB finishes loading a player asynchronously on join.
            Class<?> playerLoadEvent = Class.forName("me.neznamy.tab.api.event.player.PlayerLoadEvent");
            registerEvent(eventBus, playerLoadEvent, event -> {
                try {
                    Object tabPlayer = event.getClass().getMethod("getPlayer").invoke(event);
                    if (tabPlayer == null) {
                        return;
                    }
                    UUID uuid = (UUID) tabPlayer.getClass().getMethod("getUniqueId").invoke(tabPlayer);
                    if (uuid == null) {
                        return;
                    }
                    Bukkit.getScheduler().runTask(plugin, () -> {
                        Player online = Bukkit.getPlayer(uuid);
                        if (online != null && service.isNicked(online)) {
                            service.applyTab(online);
                        }
                    });
                } catch (Throwable ignored) {
                }
            });

            // Re-apply to all online nicked players after /tab reload.
            Class<?> tabLoadEvent = Class.forName("me.neznamy.tab.api.event.plugin.TabLoadEvent");
            registerEvent(eventBus, tabLoadEvent, event -> Bukkit.getScheduler().runTask(plugin, () -> {
                for (Player online : Bukkit.getOnlinePlayers()) {
                    if (service.isNicked(online)) {
                        service.applyTab(online);
                    }
                }
            }));
        } catch (Throwable t) {
            plugin.getLogger().warning("TAB event subscription skipped: " + t.getMessage());
        }
    }

    private static void registerEvent(Object eventBus, Class<?> eventClass, final Consumer<Object> callback) throws Exception {
        for (Method m : eventBus.getClass().getMethods()) {
            if ("register".equals(m.getName())
                    && m.getParameterTypes().length == 2
                    && m.getParameterTypes()[0] == Class.class) {
                Class<?> handlerType = m.getParameterTypes()[1];
                Object proxy = Proxy.newProxyInstance(
                        handlerType.getClassLoader(),
                        new Class<?>[]{handlerType},
                        new InvocationHandler() {
                            @Override
                            public Object invoke(Object proxyObj, Method method, Object[] args) {
                                String name = method.getName();
                                if ("equals".equals(name)) {
                                    return proxyObj == args[0];
                                }
                                if ("hashCode".equals(name)) {
                                    return System.identityHashCode(proxyObj);
                                }
                                if ("toString".equals(name)) {
                                    return "NickBookTabEventHandler";
                                }
                                if (args != null && args.length == 1) {
                                    callback.accept(args[0]);
                                }
                                return null;
                            }
                        }
                );
                m.invoke(eventBus, eventClass, proxy);
                return;
            }
        }
    }
}
