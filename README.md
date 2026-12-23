# Server Utility Commands

Homes, teleport requests, moderation tools and game night controls for your server. Only the server needs the mod, so everyone can join with a plain vanilla client.

I built it for running a server full of friends or students, where one admin has to move, quiet or organize a whole room of players at once.

## At a glance

- **Minecraft:** 1.21.1. This is the `1.21.1` branch, and the [`master` branch](https://github.com/WBMJunior-Minecraft/server-utility-commands) is for 26.1 to 26.4.1
- **Loaders:** Fabric (with Fabric API) and NeoForge 21.1.60 or newer
- **Install on:** the server. Staff can also add it to their own game for a few extras
- **Optional:** LuckPerms, Curios, Xaero's World Map, JourneyMap, VoxelMap and BlueMap
- **Download:** [Modrinth](https://modrinth.com/mod/server-utility-commands)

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
| `/sethome [name]` | Saves a home where you stand (up to 5 by default, default name `home`) |
| `/home [name]` | Teleports to a home. With one home, `/home` is enough |
| `/delhome <name>` | Deletes a home |
| `/homes` | Lists your homes; click one to go there |
| `/back` | Returns to where you were before your last teleport or death |
| `/tpa <player>` | Asks to teleport to a player |
| `/tpahere <player>` | Asks a player to teleport to you |
| `/tpaccept [player]` | Accepts a request (the newest one if no name is given) |
| `/tpdeny [player]` | Denies a request |
| `/tpacancel` | Cancels the request you sent |
| `/spawn` | Teleports to the server spawn |
| `/warp [name]` | Teleports to a warp; with no name, lists them |
| `/warps` | Lists the warps; click one to go there |
| `/rtp` (or `/wild`) | Teleports you to a random safe spot in this world (not the Nether). Players wait 5 minutes between uses unless they have `rtp.nocooldown` (operators do) |
| `/afk` | Marks you as away. Players idle for 5 minutes are marked by themselves, and moving clears it. AFK players show `[AFK]` in the tab list |

### Operator commands

| Command | What it does |
| --- | --- |
| `/setspawn` | Sets where `/spawn` goes (doesn't change the world spawn) |
| `/setwarp <name>` / `/delwarp <name>` | Creates or removes a warp |
| `/invsee <player>` | Opens a player's inventory, armor and offhand to view and edit |
| `/endersee <player>` | Opens a player's ender chest to view and edit |
| `/curiosee <player>` | NeoForge with [Curios](https://modrinth.com/mod/curios) only: opens a player's accessory slots to view and edit |
| `/vanish` (or `/v`) | Hides you from players who aren't operators, with a fake leave message. If you log out vanished, you come back vanished with no join message |
| `/socialspy` | Shows you a copy of every `/msg` between other players |
| `/admin [player]` | Opens the admin dashboard (see below), or one player's panel |
| `/mute <players> [length] [reason]` | Stops players from chatting, using `/me` and sending `/msg`. Length like `30m`, `2h`, `1d` or `1h30m`; leave it out (or use `perm`) for no end. Works on offline players and lasts through restarts |
| `/unmute <players>` / `/mutelist` | Lifts a mute, or lists everyone muted with an Unmute button |
| `/delchat <player> [count\|all]` | Deletes a player's newest chat message (or the last few, or all of them) from everyone's chat. See [Deleting chat](#deleting-chat) |
| `/delchat key <id>` | Deletes one exact message. The right-click chat menu uses it; you won't need to type it |
| `/chatlog [player]` | Shows recent chat, or one player's, with a Delete button on each message |
| `/warn <players> <reason>` | Gives a warning, kept on record |
| `/warnings <player>` / `/delwarn <player> <number>` | Lists a player's warnings, or deletes one |
| `/freeze <players>` / `/unfreeze <players>` | Holds players in place until unfrozen, even across log-outs |
| `/whois <player>` | Health, game mode, location, ping, address, play time, mute, warnings, first and last seen |
| `/seen <player>` | When a player was last online |
| `/heal [players]` / `/feed [players]` | Restores health, or hunger and saturation |
| `/fly [players] [on\|off]` / `/god [players] [on\|off]` | Flight, or being unable to take damage. With no on or off, one player is toggled, and a list is turned on (or off, if everyone in it already has it). Both stay on through deaths, game mode changes and logging out until they're turned off |
| `/nick <nickname>` / `/nick off` | Sets your display name in chat and the tab list. `&` color codes work, like `&cRed` |
| `/setnick <player> <nickname>` / `/setnick <player> off` | Sets someone else's nickname |
| `/broadcast <message>` | Sends an announcement to every player |
| `/suc reload` | Rereads the config file (needs level 3) |

### Lists of players and groups

Every operator command that takes `<players>` takes a list, written with commas and no spaces:

| You write | It picks |
| --- | --- |
| `Alice,Bob` | Alice and Bob |
| `#red` | everyone in the saved group `red` |
| `#all,!Bob` | everyone online except Bob (`!` takes players out) |
| `#nonops` / `#ops` | everyone online who isn't, or is, an operator |
| `#near:20` | players within 20 blocks of you |
| `#world:the_nether` | players in a world (`overworld`, `the_nether`, `the_end` or a modded one) |
| `#team:blue` | players on a scoreboard team |
| `#random:3` | 3 random players from the rest of the list; on its own, from everyone online |
| `@a[distance=..10]`, `@s`, `@p` | any vanilla selector; selectors that can pick mobs, like `@e`, keep only the players |

Tab completion offers names, groups and the built-in lists, and continues after a comma or `!`. A selector has to be the last entry in a list (`Bob,@a[team=red]` works, `@a,!Bob` doesn't), so use `#all,!Bob` to leave someone out. Saved groups keep offline members: mutes and warnings reach them, and other commands skip them and say how many were left out.

The same lists work in vanilla commands and other mods' commands that take players, like `/give #red bread 4`, `/tp Bob,Carol ~ ~ ~`, `/effect give #all,!Bob speed` or `/execute as #red run ...`. A list there starts with `#` or has a comma; anything else is read by the game as before, so existing commands, functions and command blocks don't change, and `#` names in `/scoreboard` stay scoreboard names. Lists count as selectors, so only operators, command blocks and functions can use them. Where a command wants one player, a list only works if it always picks one, like `#random`. Tab completion offers the groups there too, for operators, on any client: the server marks those arguments so the game asks it what to offer, and answers with the usual names and selectors plus the groups. Players without the mod on their game may still see a list underlined in red while typing; the command works all the same.

| Command | What it does |
| --- | --- |
| `/group` | Shows help for groups and lists |
| `/group list` / `/group show <group>` | Lists the groups, or who's in one, with buttons |
| `/group add <group> <players>` | Adds players, making the group if it's new |
| `/group remove <group> <players>` | Takes players out |
| `/group set <group> <players>` | Replaces who's in it, like `/group set red #red,!Bob` |
| `/group create <group> [players]` / `clear` / `delete` / `rename <group> <new name>` | Makes, empties, deletes or renames a group |
| `/group split <players> <count> [prefix]` | Shuffles players into even teams, `#team1`, `#team2` and so on, or `#<prefix>1`... |
| `/group pick <players> <count> <group>` | Puts random players into a group, like picking who's "it" |

### Events and game nights

| Command | What it does |
| --- | --- |
| `/bring <players>` | Teleports players to you. Frozen players stay frozen at the new spot |
| `/send <players> spawn` / `warp <name>` / `player <player>` / `here` | Teleports players to the spawn, a warp, a player or you |
| `/gm <mode> [players]` | Game mode for one or many: `survival`, `creative`, `adventure`, `spectator`, or `s`, `c`, `a`, `sp`, `0` to `3` |
| `/pvp off <players>` / `/pvp on <players>` | Players with PvP off can't hurt other players and can't be hurt by them, arrows included. Lasts through log-outs. `/pvp` lists who has it off |
| `/notify <players> <message>` | A chat message only those players see |
| `/announce <players> <message>` | A big title on their screens, also in chat. `Title \| subtitle` splits it in two. Text too wide for the screen wraps onto the subtitle and the line above the hotbar instead of being cut off |
| `/countdown <seconds> [players] [end message]` | Counts down on their screens with a tick each second, then shows `Go!` or your message. `/countdown stop` ends it |
| `/each <players> <command>` | Runs a command once per player, with `{player}` swapped for each name, like `/each #red give {player} bread 4`. Runs with your own permissions |

A game night might go like this:

```
/group split #nonops 2 team        shuffle everyone into #team1 and #team2
/send #team1 warp red_base         and send each team to its base
/send #team2 warp blue_base
/gm adventure #nonops              no breaking the map
/freeze #nonops                    hold everyone still for the rules
/announce #nonops Capture the flag | First to 3 wins
/unfreeze #nonops
/countdown 10 #nonops Fight!
/group remove team1 Sam            Sam had to leave early
/pvp off Sam                       or sit someone out without kicking them
/each #team1 give {player} golden_apple 1
/bring #all                        everyone back for the prizes
```

### Admin dashboard

`/admin` opens a chest-style menu that works with vanilla clients:

- **Server status:** ticks per second, milliseconds per tick, memory, players and uptime, updated every second.
- **Players:** every online player as their head. Clicking one opens their panel, with buttons to teleport to them or bring them over, open their inventory or ender chest, heal, feed, switch game mode, toggle flight and god mode, freeze, mute (left click 10 minutes, right click 1 hour, shift-click no end) or unmute, and start a warn, kick, ban or nickname in chat.
- **Muted players:** everyone muted, online or not; click to unmute.
- **Recent chat:** the newest messages; click one to delete it from everyone's chat, or shift-click to delete everything that player said recently.
- **Warps:** click to teleport; shift-click to delete.
- **Groups and events:** everyone, the non-operators and each saved group. A group's panel brings them to you, sends them to spawn, freezes or unfreezes, heals, feeds, mutes (left click 10 minutes, right click 1 hour) or unmutes, switches game mode, turns PvP or flight on or off, starts a countdown, and starts an announcement, message or `/each` in chat. A Split button shuffles the non-operators into two teams (right click for four).
- **Restarts and maintenance:** restart in 1, 5 or 15 minutes or at a time you type, cancel a restart, turn maintenance on or off with the default or your own message, and manage its allow list.
- **World:** day, night, clear weather, rain and thunder, and a broadcast button.

Requests expire after 60 seconds, or when either player leaves. Player data (homes, warnings, nickname, freeze, PvP, first and last seen) is saved in `world/serverutilitycommands/players/<uuid>.json`, and spawn, warps, mutes, groups and maintenance mode in `world/serverutilitycommands/server.json`.

### Deleting chat

When a message gets past the chat filters, staff can take it back out of everyone's chat: `/delchat Bob` removes Bob's newest message, `/delchat Bob 3` Bob's last three and `/delchat Bob all` everything Bob said recently. `/chatlog` and the Recent chat page in `/admin` show the newest messages with a Delete button on each, which helps when the bad one isn't the newest. Chat, `/me`, `/msg` and team messages can all be deleted. Each deletion is written to the server log, and other staff are told who deleted what.

On a normal online-mode server, players' messages are signed, and the game itself can remove a signed message from every player's screen, so players don't need this mod. It shows as "This chat message has been deleted by the server". Players who install Server Utility Commands themselves also lose messages that weren't signed, which happens on offline-mode servers and with mods that strip chat signatures; players without it keep seeing those. On an offline-mode server, `/me` and `/msg` arrive without any sender attached and can't be deleted.

The last 200 messages are kept in memory only and are gone after a restart. The node is `delchat`, level 2 by default.

### Right-click menu in chat

Staff who also install Server Utility Commands on their own game can manage chat without typing commands. Open the chat and right-click a player's message to get a small menu:

- **Delete message:** removes that exact message from everyone's chat.
- **Delete their recent messages:** the same as `/delchat <player> all`, after a confirmation.
- **Mute...:** pick 5 minutes, 30 minutes, 1 hour, 1 day or until unmuted, then confirm.
- **Warn...:** fills the chat box with `/warn <player> ` so you can type the reason and send it.
- **Kick:** kicks them after a confirmation (players still online only).
- **Open admin page:** opens their page in `/admin` (players still online only).

The menu only lists what you're allowed to do, and the server checks your permission again for every action, so the menu can't do anything the commands wouldn't. Your own messages and the server's own lines don't get a menu, and Escape or a click outside closes it. The server works the same without the mod on anyone's game, and the mod on your game does nothing on servers that don't run it.

### World Prune

Worlds grow with land someone flew past once and never came back to. World Prune finds those chunks and removes them, so the save gets smaller and the land regenerates fresh (with any new terrain) the next time someone goes there. It needs level 4 by default (node `prune`).

Nothing is removed without a preview, a confirmation and a backup:

1. `/prune here` looks at the chunks around you (8 chunks out by default), and `/prune scan` looks through a whole world. Either one shows what could go and why the rest stays, and draws red lines on the ground around the chunks that would go when you're close by. Nothing changes yet.
2. `/prune confirm` (or the Confirm button) first copies every chunk it will remove into a backup in `world/serverutilitycommands/prune-backups/`, then removes them. Plans expire after 10 minutes.
3. `/prune undo` puts the last removal back exactly as it was. A spot that came back after the prune and that players have spent time in since keeps what's there now, so nothing they built is lost; the undo says which spots it left. `/prune undo <backup> anyway` puts the old land back over those too. Chunks loaded at that moment are skipped and can be put back later.

A chunk stays when any of these is true:

- Players spent more than 2 minutes in it in total (the game's own inhabited time).
- It holds a sign, or a chest or other container with items that aren't untouched loot.
- It's within 8 chunks of the world spawn, the `/spawn` point, a warp, anyone's home or last location, another online player, or an area protected with `/prune protect`. The admin making the plan doesn't count, so `/prune here` can look at the land around you.
- It's loaded right now. A plan for an area can still list loaded chunks; when you confirm, any that are still loaded are skipped, and SUC tells you which so you can move away first (or confirm anyway for the rest).
- It's right next to a kept chunk, so new land never cuts through a build or a structure.

| Command | What it does |
| --- | --- |
| `/prune` or `/prune status` | Shows what World Prune is doing, and the commands |
| `/prune here [radius] [all]` | Previews a removal in the chunks around you, 8 out by default and up to 64. With `all`, every chunk in that square can go, however long it was visited |
| `/prune scan [world] [maxVisitSeconds]` | Previews a removal across a whole world, with a visit limit other than the config's if you like |
| `/prune area <world> <x1> <z1> <x2> <z2> [all]` | Previews a removal in a rectangle of chunk coordinates (block coordinates divided by 16). With `all`, every chunk in it can go, however long it was visited and whatever is built there; protected and loaded chunks still stay |
| `/prune show` / `confirm` / `cancel` | Shows your plan again, carries it out, or drops it |
| `/prune confirm anyway` | Carries out the plan even though some of its chunks are loaded, skipping those |
| `/prune outline` | Turns the red lines around your plan's chunks on or off |
| `/prune undo [backup]` | Puts a removal back, the latest one if no name is given, leaving spots players have been in since |
| `/prune undo <backup> anyway` | Puts a removal back over spots players have been in since, too |
| `/prune backups` / `backups delete <backup>` | Lists the backups with their size, or deletes one to free the space |
| `/prune protect add <name> [radius]` | Protects the chunks around where you stand (8 chunks by default) |
| `/prune protect remove <name>` / `protect list` | Removes or lists protected areas |

Only one scan, removal or undo runs at a time, and the server keeps playing while it does.

#### From the /admin menu

Admins with the `prune` permission see a **World Prune** button on the `/admin` dashboard. Its page has buttons to look around you (with the distance to pick), look at the whole world, show, confirm or cancel the plan, undo, list backups and protect an area, so no commands are needed.

#### From a map mod

If the admin's client also has SUC and one of these map mods, World Prune shows up on its full-screen map:

- [Xaero's World Map](https://modrinth.com/mod/xaeros-world-map): right-click for **Prune: barely visited chunks near here** (16 chunks around the spot) or **Prune: this chunk**. With a selection dragged on the map, they become **barely visited chunks in selection** and **every chunk in selection**.
- [JourneyMap](https://modrinth.com/mod/journeymap): right-click for **near here** and **this chunk**.
- [VoxelMap](https://modrinth.com/mod/voxelmap-updated): right-click for **near here** and **this chunk**. While its measuring tool is on, right-click another spot for **barely visited chunks in measured area** or **every chunk in measured area**.

Each one only runs `/prune area` and shows the preview in chat, so the usual Confirm step, backup and protections all apply, and players without the permission just get a "no permission" message. Players don't need SUC or the map mod to join; this is only an extra for admins who have both.

If the server runs [BlueMap](https://modrinth.com/plugin/bluemap), every plan is also drawn in red on its web map, so you can look it over from a browser before confirming. It's taken off again once the plan is confirmed, cancelled or runs out.

### Restarts and maintenance

| Command | What it does |
| --- | --- |
| `/restart` | Shows when the next restart is, with a Cancel button |
| `/restart in <wait>` | Restarts after a wait like `30s`, `10m` or `1h`, warning everyone along the way |
| `/restart now` | Restarts after a 10-second countdown |
| `/restart cancel` | Calls off a restart you started, or skips the next scheduled one. Players who were warned are told |
| `/maintenance` | Shows whether maintenance mode is on, why, and since when |
| `/maintenance on [message]` | Lets only staff and the allow list join. Everyone else online is sent home with the message, and the server list shows "Down for maintenance" |
| `/maintenance off` | Lets everyone join again and puts the server list message back |
| `/maintenance allow <player>` / `disallow <player>` | Lets a builder or tester who isn't staff in during maintenance, or takes them off the list |
| `/maintenance allowed` | Lists the allow list |

Restarts can also run on their own: set times of day in `restarts.dailyAt`, or a number of hours up in `restarts.everyHours`. Players get a chat warning 15, 5 and 1 minutes before (with a title at 1 minute), and a countdown on screen for the last 10 seconds. If World Prune is busy at that moment, the restart waits up to 10 minutes for it to finish.

A restart saves the world and stops the server cleanly, and something else has to start it again, since a mod can't start a new server once it has stopped. So restarts are only offered when the server will come back. Without that, `/restart` isn't there, the restart buttons are replaced by a note, and scheduled restarts don't run. There are two ways to turn restarts on:

- **On your own machine**, start the server with a script like the ones below. It tells the mod restarts are safe, starts the server again after a restart, and still stops for good after `/stop`. Swap the `java` line for your usual start command (for NeoForge that's usually `./run.sh nogui` or `run.bat nogui`).
- **On a host or service that starts the server again whenever it stops**, set `restarts.hostStartsServerAgain` to `true` in the config. Check your host does this first, or a restart will leave the server off.

`start.sh` (Linux and macOS):

```sh
#!/bin/sh
export SUC_RESTART_SCRIPT=1
while true; do
  rm -f .suc-restarting
  java -Xmx4G -jar server.jar nogui
  [ -f .suc-restarting ] || break
  sleep 3
done
```

`start.bat` (Windows):

```bat
@echo off
set SUC_RESTART_SCRIPT=1
:start
del /q .suc-restarting 2>nul
java -Xmx4G -jar server.jar nogui
if exist .suc-restarting goto start
```

The server log says at startup whether restarts are on and why.

Maintenance mode lasts through restarts. Staff means anyone with the `maintenance.join` node, operators by default. The `/admin` menu has a Restarts and maintenance page with buttons for all of this.

## Settings

### Permissions

Every command has a permission node, `serverutilitycommands.command.<name>`, like `serverutilitycommands.command.fly` or `serverutilitycommands.command.warp.manage`. With a permissions mod such as [LuckPerms](https://luckperms.net), give or take any node from any group. Without one, each node needs the op level set for it in the config file: 0 for everyone's commands, 2 (`/op`) for the operator commands, and 3 for `/suc reload` and unlimited homes.

On Fabric, LuckPerms is read through fabric-permissions-api, which LuckPerms includes. On NeoForge, the nodes are registered with NeoForge's permission API.

World Prune's node, `prune`, needs level 4 by default, the level of the server owner, because it deletes parts of the world.

`restart` needs level 4 by default, since it stops the server, and `maintenance` needs level 3.

Nodes that aren't commands: `vanish.see` (see vanished players), `rtp.nocooldown` (skip the `/rtp` wait), `home.unlimited` (ignore the home limit) and `maintenance.join` (join while maintenance mode is on, level 2 by default).

### Config file

`config/serverutilitycommands.json` is written the first time the server starts, with every setting at its default. Change it and run `/suc reload`, or restart.

| Setting | Default | What it does |
| --- | --- | --- |
| `homes.max` | 5 | Homes per player. 0 turns homes off |
| `teleportRequests.timeoutSeconds` | 60 | How long `/tpa` and `/tpahere` requests last |
| `randomTeleport.cooldownSeconds` | 300 | Wait between `/rtp` uses |
| `randomTeleport.maxRadius` | 10000 | The farthest `/rtp` goes from the world's center; the world border also limits it |
| `afk.autoAfkMinutes` | 5 | Idle time before someone is marked AFK. 0 turns this off |
| `nicknames.maxLength` | 24 | Longest nickname, not counting color codes |
| `vanish.lastsThroughLogout` | true | Whether vanished players come back vanished |
| `messages.broadcastPrefix` | `[Broadcast] ` | The text before `/broadcast` messages |
| `messages.titleScreenWidth` | `426` | The narrowest screen, in GUI pixels, that `/announce` and `/countdown` titles should fit. 426 covers any 16:9 window at its largest automatic GUI scale; 320 also covers 4:3 screens |
| `permissionLevels` | every node | The op level each node needs when no permissions mod decides |
| `worldPrune.maxVisitSeconds` | 120 | How long players can have spent in a chunk, in total, for World Prune to still remove it |
| `worldPrune.protectRadiusChunks` | 8 | How far around spawn, warps, homes and players chunks always stay |
| `worldPrune.bufferChunks` | 1 | How many chunks next to every kept chunk also stay |
| `worldPrune.keepChunksWithPlayerItems` | true | Keep chunks with signs or containers holding items |
| `worldPrune.planMinutes` | 10 | How long a preview can be confirmed |
| `restarts.dailyAt` | none | Times of day to restart, like `["04:00"]` or `["04:00", "16:00"]` |
| `restarts.timeZone` | the server's | Time zone for `dailyAt`, like `"America/Chicago"` |
| `restarts.everyHours` | 0 | Restart after this many hours up. 0 turns this off |
| `restarts.hostStartsServerAgain` | false | Set to `true` if your host starts the server again whenever it stops. Restarts are only offered when this is on or the server was started with the README's start script |
| `restarts.warnMinutes` | 15, 5, 1 | When players are warned before a restart |
| `restarts.kickMessage` | The server is restarting. Come back in a minute! | What players see when the server stops |
| `maintenance.defaultReason` | The server is down for maintenance. Please check back soon! | What players see when `/maintenance on` has no message |
| `maintenance.serverListMessage` | Down for maintenance | The server list text while maintenance is on. Empty leaves it alone |
| `disabledCommands` | none | Node names to switch off for everyone, like `"rtp"` or `"nick"` |

## Good to know

The 1.21.1 version does everything the 26.x one does, and uses the same config and save files, so a server that moves from 1.21.1 to 26.x keeps its homes, warps, mutes, groups and settings. World Prune backups are the exception: they hold chunks as this version of the game saved them, so undo a prune before updating the game, not after.

Updating from 1.0.0 needs nothing extra: its save files and config load as they are, and new config sections get their defaults. Do update soon, since 1.0.0 could replace a save file it couldn't read with an empty one (see the [changelog](CHANGELOG.md)).

## Building

Java 21 is required:

```
./gradlew build
```

Jars land in `fabric/build/libs` and `neoforge/build/libs`. The dependency numbers live in `versions/1.21.1.properties`.

`scripts/client-test.sh fabric` (or `neoforge`) starts a dedicated server and a real game that joins it and tries the commands, menus and chat. It needs a display.

What changed in each version is in [CHANGELOG.md](CHANGELOG.md), and releasing is described in [RELEASING.md](RELEASING.md).

## Credits

Made by WBMJunior, with Claude as co-author.

The build setup is based on [jaredlll08/MultiLoader-Template](https://github.com/jaredlll08/MultiLoader-Template) (CC0).

## License

Copyright (C) 2024-2026 Wesley Myers

Server Utility Commands is licensed under the GNU Lesser General Public License, version 3 only (LGPL-3.0-only). You're welcome to use it in any modpack or server, and to fork it, as long as changes to the mod itself stay open source under the same license. The terms are in [LICENSE.md](LICENSE.md), and the GPL-3.0 text they build on is in [COPYING](COPYING).

---

Nothing in this world is permanent, but truths like math clearly are. I hope you see the order of our universe and realize its creator is intentional. He desires a relationship with you. Jesus loves you, died for you, and lives again that you can live again free from the chains of evil. He has transformed my life, I pray He transforms yours. God bless!
