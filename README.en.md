<p align="center">
  <img src="docs/logo.png" width="180" alt="MemorialTitles">
</p>

<h1 align="center">MemorialTitles · 纪念称号</h1>

<p align="center">
  A cross-season commemorative title system for Minecraft servers — custom colors, flexible in-game display, and web-based administration.
</p>

<p align="center">
  <a href="README.md">简体中文</a> ·
  <strong>English</strong> ·
  <a href="https://github.com/PixelMC-Projects/MemorialTitles/issues">Issues</a> ·
  <a href="LICENSE">Apache-2.0</a>
</p>

---

Special server events, anniversaries, and past seasons deserve to be remembered. **MemorialTitles** keeps every player's earned titles safely stored in an external database so their keepsakes stay with them across world resets and new seasons.

## Features

| Feature | Description |
| --- | --- |
| **Persists Across Seasons** | Stores title collections in a dedicated MariaDB database, preserving veteran players' titles even when starting a fresh world. |
| **Flexible In-Game Display** | Displays equipped titles above heads, in chat, and in the Tab player list, supporting custom colors, gradients, and visibility toggles. |
| **Self-Service Switching** | Players can browse all unlocked titles and switch or hide their equipped title anytime — with seamless integration inside **PixelMC-Hub**. |
| **Web Admin Console** | Works with **PixelMC Manager** to design title styles, grant or revoke titles, inspect holders, and review audit history from a browser. |
| **Multi-Loader Support** | Available across Forge, Fabric, and NeoForge to make future Minecraft version upgrades smooth. |

## Supported Versions & Installation

Install the matching target on **both client and server** (Fabric requires Fabric API; the server requires a MariaDB database):

| Minecraft | Loader / Java | Branch |
| --- | --- | --- |
| `1.20.1` | Forge `47.3.33+` / Java 17 | [forge/1.20.1](https://github.com/PixelMC-Projects/MemorialTitles/tree/forge/1.20.1) |
| `1.20.1` | Fabric / Java 17 | [fabric/1.20.1](https://github.com/PixelMC-Projects/MemorialTitles/tree/fabric/1.20.1) |
| `1.21.1` | Fabric / Java 21 | [fabric/1.21.1](https://github.com/PixelMC-Projects/MemorialTitles/tree/fabric/1.21.1) |
| `1.21.1` | NeoForge / Java 21 | [neoforge/1.21.1](https://github.com/PixelMC-Projects/MemorialTitles/tree/neoforge/1.21.1) |

- Prebuilt JARs and companion assets are available in [Releases](https://github.com/PixelMC-Projects/MemorialTitles/releases).

## Further Reading

- [Building from Source](BUILDING.md) · [Third-Party Notices](THIRD_PARTY.md)

---

<p align="center">
  Created by <a href="https://github.com/PixelMC-Projects">zcpu · PixelMC</a> · Licensed under <a href="LICENSE">Apache-2.0</a>
</p>
