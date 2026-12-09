# NickBook (Spigot 1.8.8 / 1.8.9)

Hypixel-style `/nick` written-book setup plugin for your own Spigot 1.8.8 server (Java 17 runtime, Java 8 bytecode target).

> Note: This plugin only works on servers you control. It cannot change nicknames on the real Hypixel network.

## Features
- Packet-based virtual book setup flow (never overwrites player inventory slots).
- Steps: Rank -> Skin -> Name -> Random name reroll -> Confirmation.
- True 1.8.8 NMS `GameProfile` disguise: hides your real username above your head, in tab, and in player packets, and swaps your skin (normal / Steve-Alex / custom random skins).
- Action bar while nicked: `&fYou are currently &cNICKED`.
- Automatic TAB API hook: syncs profile name changes, updates tablist and nametag prefix/name, clears suffixes and UnlimitedNameTag subtitle lines, and re-applies on join and `/tab reload`.
- PlaceholderAPI expansion (`%nickbook_name%`, `%nickbook_prefix%`, `%nickbook_suffix%`, `%nickbook_displayname%`, `%nickbook_realname%`, `%nickbook_is_nicked%`).
- LuckPerms real prefix/suffix support via reflection (no compile dependency).
- Safe with LPC (does not override chat when LPC is installed; includes fallback chat formatting when LPC is absent).

## Commands
- `/nick` - Open setup book (Rank step)
- `/nick reset` - Reset nickname, real username, skin, and TAB lines
- `/nick rank <rank>` - Choose rank and open Skin step
- `/nick skin <normal|alex|steve|random|previous>` - Choose skin and open Name step
- `/nick name random` - Generate a random candidate and open Reroll screen
- `/nick name previous` or `/nick _use` - Apply the candidate name and open Confirmation

## Build
GitHub Actions builds `target/nickbook-1.3.0.jar` using Temurin JDK 17 with Java 8 bytecode target.
