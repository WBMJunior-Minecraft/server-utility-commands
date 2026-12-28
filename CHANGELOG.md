# Changelog

## 1.1.3

### Fixed
- `/rtp` made the whole server stop for a few seconds, for everyone, while it made the new place. It now looks in the background, says so, and teleports you a moment later.
- Staff who get their permissions from LuckPerms or another permissions mod, and aren't operators, couldn't join during maintenance. The server asked for their permission too early to get an answer.
- For the same reason, such staff who logged out vanished came back visible, with a join message. They now stay vanished.
- `/home`, `/spawn`, `/warp`, `/back`, `/rtp` and an accepted `/tpa` during a fall kept the fall, so you died on arrival. They now start you fresh.
- A player frozen in mid-air built up a long fall while standing still, and died after being unfrozen. That no longer happens.
- Players with `/fly` on dropped out of the air when they logged back in, were unfrozen or had their game mode changed. They now keep flying.
- The deaths and advancements of a vanished player were still announced to everyone. Now only players who can see vanished players get them.
- If someone was made an operator while a player was vanished, that player stayed invisible to them even after coming back, until one of them rejoined. Now a change of operator status or permission shows or hides vanished players within a second.
- `/vanish` said it ends when you log out, though by default it doesn't. The message now follows the `vanish.lastsThroughLogout` setting.
- Pressing F over an icon in the `/admin` menus left a copy of the icon in your other hand on your screen. It wasn't a real item, and it's gone now.
- `/home` said "Welcome" and `/tpaccept` said the request was accepted, even when the teleport didn't happen. They now say it didn't.

## 1.1.2

### Minecraft 1.21.1
- First version for 1.21.1, on Fabric and NeoForge, with every feature the 26.x version has. Config and save files are the same, so they can move to 26.x later.
- What's different on 1.21.1: the game never asks "Are you sure you want to run this command?" on chat buttons, so staff buttons like [Unmute] run on the first click.
- Everything listed under 1.1.1 below is in it too, apart from what only concerns 26.x.
- World Prune works beside C2ME: scans, removals and undo all leave partly loaded chunks alone there too.

## 1.1.1

### Added
- `/mute <players>` suggests lengths (10m, 30m, 1h, 1d, 7d, perm) as you type.

### Fixed
- Tab completion for `/tp` and `/teleport` was empty for operators in 1.1.0: no names, selectors, groups or `~`. Two of its arguments both asked the server for suggestions, and the game only keeps its newest question, so it dropped both. Now only one argument at each spot asks, and every other command that takes players or places completes as before.
- Clicking a chat button for a command everyone can use, like [Accept] on a teleport request, a home in `/homes` or a warp in `/warps`, opened the game's "Are you sure you want to run this command?" screen first. The game asks that before any button whose command a player with no permissions couldn't run, and SUC's everyone-level commands counted as needing permission. They don't now. Buttons for staff commands, like [Unmute] or [Turn off], still get the game's question, as vanilla's own operator commands do.
- `/prune here`, `/prune area` and `/prune confirm` said chunks were loaded "because a player is close by" even when the player had just left. The game takes a minute or so to finish unloading chunks, so the message now says a player is near or left in the last minute, and to wait a minute before confirming again.
- A vanished player was still listed by `/list` and counted and named on the server list. Players who can't see vanished players now get neither.
- `/maintenance on` wrote its server list message into server.properties. If the server restarted while maintenance was on, the old message was lost for good. The maintenance message is now only shown on the server list, and server.properties is never changed. If server.properties already has the maintenance message as its own, the log says so at start-up, so it can be set back by hand.
- On 26.4, operators got no tab completion for warp and home names in `/warp`, `/setwarp`, `/delwarp`, `/home`, `/sethome` and `/delhome`. The game's command list treated those arguments as copies of vanilla `/tag`'s, which has no completion. They're now called `<warp>` and `<home>`, and `/prune protect`'s is `<place>`.
- `/whois` showed a nickname with its color codes, like `&aBobby`. It now shows the nickname in its colors.
- The `/admin` menu's head icons showed the item line "When on Head: -100% Waypoint Transmit Range". Menu icons no longer show their item's own attribute lines.
- NeoForge no longer shows a "Warnings while loading mods" screen about the mod's `logoFile`. The icon now uses `iconFile`, which NeoForge asks for. Very old NeoForge 26.1.2 builds don't read it and show no icon in the mod list.

## 1.1.0

**Update soon if you run 1.0.0.** If SUC's save file (`server.json`) or a player's file couldn't be read, for example after a typo while editing it by hand, 1.0.0 started fresh and the next save replaced the file with an empty one. Every warp, mute, group and home in it was gone. 1.1.0 keeps a copy of the unreadable file and says in the log where it is, so nothing is lost. Updating needs nothing else: files saved by 1.0.0 load as they are.

### Fixed
- A save file that couldn't be read is copied aside as `<name>.unreadable-<time>` before SUC starts fresh, instead of being overwritten with an empty one on the next save. This covers server.json (warps, mutes, groups, spawn) and each player's file (homes, warnings, nickname).
- One damaged entry in server.json, like a group member or mute that isn't keyed by a player id, no longer breaks every command that reads it. It's left out with a warning and the rest loads.
- Vanished players could be found by typing their name: `/tpa`, `/msg` and other commands that take a player name reached them, which told everyone they were online. Players who can't see vanished players now get "No player was found", as if they'd logged out. Selectors used by operators and command blocks still find everyone.
- A muted player could still talk to their team with `/teammsg` or `/tm`.
- `/rtp` turned down any spot with grass, flowers or snow on the ground, so in most worlds it often said it couldn't find a safe spot. It now only turns down spots with something solid, water, lava, fire, berry bushes, powder snow or cobwebs in the way.
- Player lists take every selector the game has. `/feed @s` and the like were refused with a message about mobs, as were `@n` and `@e[type=player]`, in every command that takes players, and in `/warnings`, `/delwarn`, `/whois` and `/seen`.
- In singleplayer and LAN worlds, active players no longer flip between AFK and not AFK every second. The idle check now uses the game's own clock.
- After dying with `/fly` on, players can fly again right away. The server kept their flight, but the game hadn't told their client.

### Added
- Tab completion offers groups and lists in vanilla commands and other mods' commands that take players or entities, like `/give #` or `/tp Bob,`, for operators on any client. Names, selectors and the mob you're looking at are still offered as before.
- Player lists and groups work in vanilla commands and other mods' commands that take players, like `/give #red bread 4` or `/tp Bob,Carol ~ ~ ~`. Only operators, command blocks and functions can use them, and anything the game could already read is read as before.
- World Prune (`/prune`): removes chunks players barely visited, so the save shrinks and the land regenerates fresh. Every removal is previewed first, needs a confirmation, and is backed up so `/prune undo` can put it back. Chunks near spawn, warps, homes, players and protected areas stay, along with chunks people spent time in or left signs or items in.
- `/prune undo` leaves alone any chunk that came back after the prune and that players have spent time in since, so builds made after a prune aren't wiped, and says where those chunks are. `/prune undo <backup> anyway` puts the old land back over them too.
- Protected areas for World Prune: `/prune protect add`, `remove` and `list`.
- `/prune here` previews a removal around you, with red lines on the ground around the chunks that would go (`/prune outline` turns them off).
- A World Prune page in the `/admin` menu, so pruning needs no commands.
- With Xaero's World Map, JourneyMap or VoxelMap on the client, World Prune entries in the map's right-click menu preview a removal for a spot or a selected area.
- With BlueMap on the server, a World Prune plan is drawn on its web map until it's confirmed or dropped.
- `/prune confirm anyway` carries out a plan while some of its chunks are loaded, skipping those.
- New config section `worldPrune` and permission node `prune` (level 4 by default).
- Long `/announce` and `/countdown` titles wrap onto the subtitle and the line above the hotbar instead of running off the screen. The config setting `messages.titleScreenWidth` sets how narrow a screen to plan for.
- `/restart`: restart in a set time or now, with chat warnings and an on-screen countdown, or cancel. Restarts can also run daily at set times or after so many hours up (config section `restarts`). The server stops cleanly and comes back through the start script in the README, or a host that starts it again (`restarts.hostStartsServerAgain`). With neither, restarts aren't offered, since they would only stop the server.
- `/maintenance`: only staff and an allow list can join, everyone else is told why, and the server list shows a short message. It lasts through restarts (config section `maintenance`).
- A Restarts and maintenance page in the `/admin` menu.
- New permission nodes `restart` (level 4), `maintenance` (level 3) and `maintenance.join` (level 2).
- `/delchat` deletes a player's chat messages from everyone's chat after they were sent, and `/chatlog` and a Recent chat page in `/admin` show recent messages with a Delete button on each. Signed messages disappear for everyone; unsigned ones disappear for players who also have this mod installed. New permission node `delchat` (level 2).
- A right-click menu in chat for staff who also install the mod on their own game: delete that message, delete the player's recent messages, mute for a set time, warn, kick or open their `/admin` page. It lists only what the staff member is allowed to do, the server checks each action again, and kick and mute ask to confirm. Servers still work with vanilla clients.
- The server log says when restarts are off and why, so a missing `/restart` is easier to explain.

### Changed
- `/fly` and `/god` now last through deaths, game mode changes and logging out, until they're turned off.

## 1.0.0

Rewritten for Minecraft 26.x, with Fabric and NeoForge builds from one codebase.

### Fixed
- The server no longer crashes when a teleport request expires.
- `/home` works after dying or leaving the End, and players who never set a home no longer get one at 0, 0, 0.
- `/tpaccept` only accepts requests that were sent to you.
- `/tpahere` now moves the accepting player to the requester.
- `/tpacancel` no longer errors when the other player is offline.
- The mod's source link now points at this repository.

### Changed
- Teleport requests last 60 seconds instead of 10, and end if either player leaves.
- Accept and Deny buttons in chat.
- Multiple named homes (up to 5), `/homes` list, `/delhome`.
- New `/back` command.

### Added
- `/spawn` and `/setspawn`.
- Warps: `/warp`, `/warps`, `/setwarp`, `/delwarp`.
- `/invsee` and `/endersee` for operators.
- `/vanish` for operators: hidden from the tab list and from other players, with fake leave and join messages.
- `/socialspy` for operators.
- Homes saved by the 1.20.1 version are not carried over.
- `/admin` dashboard: server status, player list and per-player panels, muted players, warps, and time and weather buttons. It's a chest menu, so players still don't need the mod.
- Muting with a length and reason (`/mute`, `/unmute`, `/mutelist`). Muted players can't chat, use `/me` or send `/msg`.
- Warnings (`/warn`, `/warnings`, `/delwarn`), `/freeze` and `/unfreeze`, `/whois` and `/seen`.
- A config file, `config/serverutilitycommands.json`, for the home limit, request timeout, `/rtp` cooldown and radius, AFK time, nickname length, broadcast prefix, op levels and switched-off commands. `/suc reload` rereads it.
- Permission nodes for every command, read from LuckPerms or any other permissions mod, with op levels as the fallback.
- Vanish lasts through log-outs: a player who leaves vanished comes back vanished, with no join message or tab list entry for other players.
- `/curiosee` on NeoForge with Curios installed.
- `/heal`, `/feed`, `/fly`, `/god`, `/nick`, `/setnick`, `/broadcast`, `/afk` (with automatic AFK after 5 minutes) and `/rtp`.
- Player lists: every operator command that takes players takes a comma list, like `Alice,Bob`, `#all,!Bob`, `#nonops`, `#near:20`, `#world:the_nether`, `#team:red`, `#random:3` or a selector, with tab completion. A list gets one summary line instead of a line per player.
- Saved player groups with `/group`: add, remove, set, rename, delete, list and show, plus `/group split` for random even teams and `/group pick` for random players. Use one anywhere as `#name`.
- Commands for events and game nights: `/bring`, `/send` (to spawn, a warp or a player), `/gm` for game mode, `/pvp on|off` per player, `/notify`, `/announce` (titles), `/countdown` and `/each`. Tab completion covers every part of them, including the command `/each` runs and `{player}`.
- `/fly` and `/god` take a list and an optional `on` or `off`.
- A Groups and events screen in `/admin`, with buttons for a whole group at once.
