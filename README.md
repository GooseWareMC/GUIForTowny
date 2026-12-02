# GUI For Towny

## 🌍 Overview
A point-and-click interface for Towny, built on Minecraft's native dialog screens. Players can run their towns, nations and plots with a few clicks instead of commands.

🚧 This plugin is in early development, and is not yet ready for use on a server.

## 🎮 Opening the GUI
- Press **G** (Minecraft's *Quick Actions* key) to open the Towny hub.
- Or type **`/gft`** (or `/guifortowny`). Jump straight to a section with `/gft town`, `/gft nation`, `/gft plot`, `/gft me`, `/gft map`, `/gft invites`, `/gft browse`, `/gft info`, `/gft world` or `/gft admin`.

## ✨ What it covers
- **Your profile**: plot rules and permissions, friends, display helpers, your plots, bail.
- **Towns**: found or join, residents and ranks, invites, land and claims, bank, settings, rules, permissions, outlaws and trust, jail, plots, outposts, and buying or selling a town.
- **Nations**: found or join, towns, allies and enemies, invites, bank, settings, rules, ranks and sanctions.
- **Plots**: buy and sell, type and name, rules, permissions, per-player overrides, trust, plot groups, districts and jail cells.
- **Browse**: towns and nations sorted by size, land, wealth, age and more, plus top lists and a colour map.
- **World settings** and the **admin panel** (`/townyadmin`), for staff with the right permissions.

## ⚙ How it works
- **Lists and info** are drawn in the GUI from Towny's data.
- **Actions** run the real Towny command as the player, so Towny's own permissions, costs, cooldowns and rules always apply. Buttons only show when the player has the matching Towny permission.
- **Towny's replies** go to chat as normal. The GUI also checks Towny afterwards and shows whether the action worked.
- **Towny's confirmations** ("Are you sure?") appear as Confirm/Cancel dialogs.

## 📋 Requirements
- Paper (or Folia) 1.21.7 or newer
- Towny 0.103 or newer

## 🔧 Configuration
`config.yml` controls how often, and for how long, the GUI checks whether an action worked. All GUI text can be changed or translated by adding keys to `plugins/GUIForTowny/lang.yml`.

## 🙏 Credits
Originally based on [TownyMenus](https://github.com/TownyAdvanced/TownyMenus) by Warriorrrr, and since rewritten.

GUI For Towny is a separate project, and is not affiliated with or endorsed by TownyMenus or TownyAdvanced.

## 📜 Licence
[GNU General Public License v3.0](LICENSE), the same licence as TownyMenus.
