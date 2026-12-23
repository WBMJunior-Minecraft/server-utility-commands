<!--
Modrinth page for Server Utility Commands. Paste everything below this comment into the project's Description.
This copy already lists Minecraft 1.21.1. Use it once the 1.21.1 version is released, and copy it to the master branch then.

Name: Server Utility Commands
Slug: server-utility-commands
Summary: Homes, teleport requests, moderation tools and game night controls for your server. Only the server needs the mod, so players can join with a vanilla client.
Categories: Management, Social, Utility
Environment: Server required, client optional
License: LGPL-3.0-only
Source: https://github.com/WBMJunior-Minecraft/server-utility-commands
Issues: https://github.com/WBMJunior-Minecraft/server-utility-commands/issues
-->

**If your server still runs version 1.0.0, please update when you can.** In 1.0.0, a save file that couldn't be read, for example after a typo while editing it by hand, was replaced with an empty one, and its homes, warps, mutes or groups were lost. Newer versions keep a copy of the file instead, and files saved by 1.0.0 load as they are.

Homes, teleport requests, moderation tools and game night controls for your server. Only the server needs the mod, so everyone can join with a plain vanilla client.

I built it for running a server full of friends or students, where one admin has to move, quiet or organize a whole room of players at once.

## At a glance

- **Minecraft:** 1.21.1, and 26.1 to 26.4.1
- **Loaders:** Fabric (with Fabric API) and NeoForge
- **Install on:** the server. Staff can also add it to their own game for a few extras
- **Optional:** LuckPerms, Curios, Xaero's World Map, JourneyMap, VoxelMap and BlueMap

## What it does

- **Homes and travel:** homes, `/back`, teleport requests, spawn, warps and random teleport.
- **Moderation:** timed mutes with reasons, warnings on record, freeze, vanish, social spy, and inventory and ender chest viewing.
- **Whole groups at once:** operator commands that take players also take lists like `Alice,Bob`, `#all,!Bob`, `#near:20` or `#random:3`, and you can save groups like `#red`.
- **Game nights:** shuffle players into teams, send them to their bases, switch game modes, turn PvP off for some players, and put titles and countdowns on their screens.
- **World Prune:** shrink a big world by removing land players barely visited, with a preview, a backup and an undo.
- **Restarts and maintenance:** restart with warnings and an on-screen countdown, on a schedule or on demand, and let only staff in while you work.
- **Chat cleanup:** delete a message from everyone's chat after it's sent. Staff who also install the mod can right-click a message to delete, mute, warn or kick.
- **Admin dashboard:** `/admin` opens a clickable menu that works on vanilla clients, for server status, players, groups, mutes, recent chat, warps, time and weather, World Prune, restarts and maintenance.

## How to use it

### Commands for everyone

| Command | What it does |
| --- | --- |
| `/sethome [name]` / `/home [name]` | Saves a home where you stand, or takes you back to it (5 homes by default) |
| `/homes` / `/delhome <name>` | Lists your homes to click on, or deletes one |
| `/back` | Returns to where you were before your last teleport or death |
| `/tpa <player>` / `/tpahere <player>` | Asks to teleport to a player, or asks them to come to you |
| `/tpaccept` / `/tpdeny` / `/tpacancel` | Accepts, denies or cancels a request |
| `/spawn` / `/warp [name]` / `/warps` | Teleports to the spawn or a warp, or lists the warps |
| `/rtp` (or `/wild`) | Takes you to a random safe spot, with a 5 minute wait between uses |
| `/afk` | Marks you as away. Idle players are marked automatically |

### Commands for operators

| Command | What it does |
| --- | --- |
| `/mute <players> [length] [reason]` / `/unmute` / `/mutelist` | Stops chat, `/me` and `/msg`, for a length like `30m` or `1d`, or with no end. Works on offline players |
| `/warn <players> <reason>` / `/warnings` / `/delwarn` | Gives warnings that stay on record |
| `/freeze <players>` / `/unfreeze <players>` | Holds players in place, even across log-outs |
| `/vanish` | Hides you from everyone who isn't an operator, with a fake leave message |
| `/invsee` / `/endersee` / `/curiosee` | Opens a player's inventory, ender chest or Curios slots (NeoForge) to view and edit |
| `/whois <player>` / `/seen <player>` | A player's details, or when they were last online |
| `/heal` / `/feed` / `/fly` / `/god` | For one player or a whole list |
| `/nick` / `/setnick` | Nicknames in chat and the tab list, with `&` colors |
| `/socialspy` / `/broadcast` | Reads private messages, or announces to everyone |
| `/setspawn` / `/setwarp` / `/delwarp` | Sets the spawn and manages warps |
| `/delchat <player> [count \| all]` / `/chatlog` | Deletes a player's recent chat messages from everyone's chat, or lists recent chat with Delete buttons |
| `/restart [in <wait> \| now \| cancel]` | Restarts with chat warnings and a countdown, or calls one off |
| `/maintenance on [message]` / `off` / `allow <player>` | Lets only staff and an allow list join |

### Lists of players and saved groups

Anywhere a command takes `<players>`, you can write a list with commas and no spaces. Tab completion helps with every part.

| You write | It picks |
| --- | --- |
| `Alice,Bob` | Alice and Bob |
| `#red` | everyone in your saved group `red` |
| `#all,!Bob` | everyone online except Bob |
| `#nonops` / `#ops` | everyone who isn't, or is, an operator |
| `#near:20` | players within 20 blocks of you |
| `#world:the_nether` / `#team:blue` | players in a world, or on a scoreboard team |
| `#random:3` | 3 random players |
| `@a[distance=..10]` | any vanilla selector |

For operators and command blocks, lists and groups also work in vanilla commands and other mods' commands, like `/give #red bread 4` or `/tp #team1 ~ ~ ~`.

Save groups with `/group add red Alice,Bob`, shuffle players into even teams with `/group split #nonops 2`, or pick someone at random with `/group pick #all 1 it`. Groups remember offline members too.

### Events and game nights

| Command | What it does |
| --- | --- |
| `/bring <players>` | Teleports players to you |
| `/send <players> spawn` / `warp <name>` / `player <name>` | Sends players somewhere |
| `/gm <mode> [players]` | Sets game mode for one player or many |
| `/pvp off <players>` / `/pvp on <players>` | Players with PvP off can't hurt other players or be hurt by them |
| `/notify <players> <message>` | A chat message only they see |
| `/announce <players> <title \| subtitle>` | A big title on their screens |
| `/countdown <seconds> [players] [end message]` | Counts down on their screens, then shows "Go!" or your message |
| `/each <players> <command>` | Runs any command once per player, with `{player}` for each name |

A capture the flag night might go like this:

```
/group split #nonops 2 team
/send #team1 warp red_base
/send #team2 warp blue_base
/gm adventure #nonops
/announce #nonops Capture the flag | First to 3 wins
/countdown 10 #nonops Fight!
/each #team1 give {player} golden_apple 1
/bring #all
```

### World Prune

Worlds fill up with land someone flew past once. World Prune removes those chunks so the save gets smaller and the land comes back fresh, with any new terrain, the next time someone goes there.

- `/prune here` or `/prune scan` shows what would go and why the rest stays, with red lines on the ground around it.
- Chunks people spent time in, chunks with signs or stored items, and chunks near spawn, warps, homes, players and protected areas always stay.
- `/prune confirm` backs everything up before removing it, and `/prune undo` puts it back. Undo leaves any spot players have been in since, so nothing they built afterwards is lost.
- Admins can do it all from `/admin`, or by right-clicking on Xaero's World Map, JourneyMap or VoxelMap if they have this mod on their own game too. BlueMap shows the plan on its web map.

## Settings

- **Config file:** `config/serverutilitycommands.json` sets home limits, cooldowns, the `/rtp` range, AFK time, restart times and more. `/suc reload` applies changes without a restart.
- **Permissions:** every command has a node like `serverutilitycommands.command.fly`, so LuckPerms can give or take any of them. Without a permissions mod, normal op levels decide.

## Good to know

- On NeoForge, 1.21.1 needs 21.1.60 or newer.
- If you prune a world on 1.21.1, please finish any undo before you upgrade it to 26.x. World Prune's backups don't carry over between those versions.
- `/restart` needs the start script from the [README](https://github.com/WBMJunior-Minecraft/server-utility-commands#restarts-and-maintenance), or a host that starts the server again by itself. Without either, the command stays off so your server isn't left down by accident.
- Without a permissions mod, `/prune` and `/restart` need op level 4, the server owner's level.
- An older Fabric version for 1.20.1 to 1.20.6 is still on the Versions tab. It has far fewer features than this page lists.

## Thank you

Thank you for giving Server Utility Commands a try. Feature requests are always welcome, and if something isn't working, please feel free to tell me on [GitHub](https://github.com/WBMJunior-Minecraft/server-utility-commands/issues).

Made by WBMJunior, with Claude as co-author. Licensed under LGPL-3.0: you're welcome to use it in any modpack or server, and to fork it, as long as changes to the mod itself stay open source under the same license.

---

Nothing in this world is permanent, but truths like math clearly are. I hope you see the order of our universe and realize its creator is intentional. He desires a relationship with you. Jesus loves you, died for you, and lives again that you can live again free from the chains of evil. He has transformed my life, I pray He transforms yours. God bless!
