# GUI For Towny

A point-and-click interface for [Towny](https://github.com/TownyAdvanced/Towny), a comprehensive land management and geopolitical solution for Minecraft.

## 📦 Installation
- Check that your server is running [Paper](https://papermc.io/downloads/paper) 1.21.7+ or [Folia](https://papermc.io/downloads/folia) 1.21.7+
- Check that your server is running  [Towny](https://github.com/TownyAdvanced/Towny/releases) 0.103.4.0+.
- Download the plugin .jar file from the [GUI For Towny Release Page](https://github.com/GooseWareMC/GUIForTowny/releases/latest), put it in your server's `plugins` folder, and restart the server.

## 🚀 Quick Start
- Press **G** or type **`/gft`**.
- Do just about everything Towny can do, without typing commands.
- Every action goes through Towny, so the normal permissions, costs and rules apply.

## 🧩 API
Other plugins can add their own buttons to the GUI, by listening for these events and calling `addButton`:
- `TownScreenEvent`: the town screen
- `NationScreenEvent`: the nation screen
- `ProfileScreenEvent`: the resident screen for the GUI user
- `PlotScreenEvent`: the screen for the plot the GUI user is standing on
- `MapScreenEvent`: the map screen
- `WorldScreenEvent`: the world screen
- `AdminToolsScreenEvent`: the admin tools screen
- `AllTownsScreenEvent`: the screen listing all towns
- `AllNationsScreenEvent`: the screen listing all nations
- `AllResidentsScreenEvent`: the screen listing all residents
- `AllWorldsScreenEvent`: the screen listing all worlds

## 🤝 Contributing
- Found a bug or have an idea? Please [open an issue](https://github.com/GooseWareMC/GUIForTowny/issues/new/choose).
- Want to help with the code? See how to [contribute to the plugin](CONTRIBUTING.md).

## 🙏 Credits
* Designed by Goosius, with input from Llama, Warrior, nozzhka, NeumimTo, and Sulky_While.
* Prototyping / Vibe-Coding by Goosius
* Code Cleanup & Polishing by Goosius
* Code Reviewing on GitHub by Goosius
* Testing by Goosius
* Originally based on [TownyMenus](https://github.com/TownyAdvanced/TownyMenus) by Warrior.
* A huge thanks to the [TownyAdvanced](https://github.com/TownyAdvanced) team, whose years of dedicated work have made Towny the foundation of countless Minecraft communities, and without whom this add-on would not even be possible.

## 📜 Licence
[GPL v3.0](LICENSE)
