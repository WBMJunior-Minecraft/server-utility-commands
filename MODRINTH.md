Homes, teleport requests, moderation tools and game night controls for Minecraft 1.21.1 and 26.x servers, on Fabric and NeoForge. Only the server needs the mod, so everyone joins with a plain vanilla client.

I built it for running a server full of friends or students, where one admin has to move, quiet or organize a whole room of players at once. Feature requests are always welcome.

**1.1.0 fixes a bug that could lose data.** In 1.0.0, if `server.json` or a player's file couldn't be read, for example after a typo while editing it by hand, the next save replaced it with an empty one, and its warps, mutes, groups or homes were gone. 1.1.0 keeps a copy of the unreadable file instead. Files saved by 1.0.0 load as they are, so updating needs nothing else.

## Highlights

- **Homes and travel:** homes, `/back`, teleport requests, spawn, warps and random teleport.
- **Moderation:** timed mutes with reasons, warnings on record, freeze, vanish, social spy, and inventory and ender chest viewing.
- **Whole groups at once:** every operator command takes lists like `Alice,Bob`, `#all,!Bob`, `#near:20` or `#random:3`, and you can save groups like `#red`.
- **Game nights:** shuffle players into teams, send them to their bases, switch game modes, turn PvP off for some players, and put titles and countdowns on their screens.
- **World Prune:** shrink a big world by removing land players barely visited, with a preview, a backup and an undo. Works from `/admin` or from Xaero's World Map, JourneyMap, VoxelMap and BlueMap.
- **Restarts and maintenance:** restart with warnings and an on-screen countdown, on a schedule or on demand, and let only staff in while you work.
- **Chat cleanup:** delete a message from everyone's chat after it's sent, and right-click a message to delete, mute, warn or kick, for staff who also install the mod.
- **Admin dashboard:** `/admin` opens a clickable menu for players, groups, mutes, warps, weather, World Prune, restarts and server status.
- **Plays well with others:** a permission node for every command (LuckPerms works), and a config file for limits and cooldowns.

## Everyone's commands

| Command | What it does |
| --- | --- |
| `/sethome [name]` / `/home [name]` | Saves a home where you stand, or takes you back to it (5 homes by default) |
| `/homes` / `/delhome <name>` | Lists your homes to click on, or deletes one |
| `/back` | Returns to where you were before your last teleport or death |
| `/tpa <player>` / `/tpahere <player>` | Asks to teleport to a player, or asks them to come to you |
| `/tpaccept` / `/tpdeny` / `/tpacancel` | Accepts, denies or cancels a request |
| `/spawn` / `/warp [name]` / `/warps` | Teleports to the spawn or a warp, or lists the warps |
| `/rtp` (or `/wild`) | Takes you to a random safe spot, with a 5 minute wait between uses |
| `/afk` | Marks you as away. Idle players are marked by themselves |

## Operator commands

| Command | What it does |
| --- | --- |
| `/mute <players> [length] [reason]` / `/unmute` / `/mutelist` | Stops chat, `/me` and `/msg`, for a length like `30m` or `1d`, or with no end. Works on offline players |
| `/warn <players> <reason>` / `/warnings` / `/delwarn` | Gives warnings that stay on record |
| `/freeze <players>` / `/unfreeze <players>` | Holds players in place, even across log-outs |
| `/vanish` | Hides you from everyone who isn't an operator, with a fake leave message |
| `/invsee` / `/endersee` / `/curiosee` | Opens a player's inventory, ender chest or Curios slots to view and edit |
| `/whois <player>` / `/seen <player>` | A player's details, or when they were last online |
| `/heal` / `/feed` / `/fly` / `/god` | For one player or a whole list |
| `/nick` / `/setnick` | Nicknames in chat and the tab list, with `&` colors |
| `/socialspy` / `/broadcast` | Reads private messages, or announces to everyone |
| `/setspawn` / `/setwarp` / `/delwarp` | Sets the spawn and manages warps |
| `/delchat <player> [count \| all]` / `/chatlog` | Deletes a player's recent chat messages from everyone's chat, or lists recent chat with Delete buttons |
| `/restart [in <wait> \| now \| cancel]` | Restarts with chat warnings and a countdown, or calls one off. Needs the start script from the README or a host that starts the server again |
| `/maintenance on [message]` / `off` / `allow <player>` | Lets only staff and an allow list join |

## Lists of players and saved groups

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

Lists and groups also work in vanilla commands and other mods' commands, like `/give #red bread 4` or `/tp #team1 ~ ~ ~`, and tab completion offers them there too, for operators and command blocks.

Save groups with `/group add red Alice,Bob`, shuffle players into even teams with `/group split #nonops 2`, or pick someone at random with `/group pick #all 1 it`. Groups remember offline members too.

## Events and game nights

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

## Admin dashboard

`/admin` opens a chest menu that works on vanilla clients:

- **Server status:** TPS, tick time, memory, players and uptime, live.
- **Players:** click a head to teleport, heal, freeze, mute, change game mode, open their inventory and more.
- **Groups:** run a whole group from one screen, or shuffle everyone into teams with one click.
- **Mutes, warps and world:** unmute, jump to warps, and set the time and weather.

## World Prune

Worlds fill up with land someone flew past once. World Prune removes those chunks so the save gets smaller and the land comes back fresh, with any new terrain, the next time someone goes there.

- `/prune here` or `/prune scan` shows what would go and why the rest stays, with red lines on the ground around it.
- Chunks people spent time in, chunks with signs or stored items, and chunks near spawn, warps, homes, players and protected areas always stay.
- `/prune confirm` backs everything up before removing it, and `/prune undo` puts it back. Undo leaves any spot players have been in since, so nothing they built afterwards is lost.
- Admins can do it all from `/admin`, or by right-clicking on Xaero's World Map, JourneyMap or VoxelMap. BlueMap shows the plan on its web map.

## Permissions and config

Every command has a node like `serverutilitycommands.command.fly`, so LuckPerms can give or take any of them. Without a permissions mod, normal op levels decide. `config/serverutilitycommands.json` sets home limits, cooldowns, the `/rtp` range, AFK time and more, and `/suc reload` applies changes without a restart.

## Versions

Minecraft 1.21.1, 26.1.x, 26.2, 26.3 and 26.4, each on Fabric (with Fabric API) and NeoForge. Every version has the same features and uses the same config and save files. Older versions for 1.20.x are still on the Versions tab.

Made by WBMJunior, with Claude as co-author.

---

Nothing in this world is permanent, but truths like math clearly are. I hope you see the order of our universe and realize its creator is intentional. He desires a relationship with you. Jesus loves you, died for you, and lives again that you can live again free from the chains of evil. He has transformed my life, I pray He transforms yours. God bless!
