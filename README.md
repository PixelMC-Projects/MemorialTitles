<p align="center">
  <img src="docs/logo.png" width="180" alt="MemorialTitles">
</p>

<h1 align="center">MemorialTitles · 纪念称号</h1>

<p align="center">
  为联机服务器留住活动与回忆的跨周目纪念称号系统——支持自定义配色、多位置展示与网页后台管理。
</p>

<p align="center">
  <strong>简体中文</strong> ·
  <a href="README.en.md">English</a> ·
  <a href="https://github.com/PixelMC-Projects/MemorialTitles/issues">反馈问题</a> ·
  <a href="LICENSE">Apache-2.0</a>
</p>

---

每一次开荒、节日活动、或是服务器周目更迭，都值得给一起玩过的朋友留下一份永久纪念。**MemorialTitles（纪念称号）** 将玩家的称号收藏持久化保存在独立数据库中，哪怕服务器换档、换周目，曾经获得的称号依然陪伴在玩家身旁。

## 核心特性

| 特性 | 说明 |
| --- | --- |
| **跨存档永久珍藏** | 称号数据独立存储在 MariaDB 数据库中，服务器重置世界或开启新周目时，老玩家的纪念称号完整保留。 |
| **多位置优雅展示** | 支持在玩家头顶、聊天消息与 Tab 玩家列表展示已佩戴称号，支持渐变色、自定义颜色与展示隐私控制。 |
| **游戏内自由切换** | 玩家可随时在游戏内查看全部已获得称号，自由切换当前佩戴或隐藏展示；搭配 **PixelMC-Hub** 可在旅人手册中直接管理佩戴。 |
| **网页后台可视化管理** | 配套 **PixelMC Manager** 网页后台：创建与预览称号样式、按玩家批量发放/撤销、查看持有者清单与操作历史。 |
| **支持多版本与加载器** | 提供 Forge、Fabric 与 NeoForge 多端构建，方便服务器跨版本升级时平滑延续称号体系。 |

## 支持版本与安装

客户端与服务端均需安装同一目标版本（Fabric 需安装 Fabric API；服务端需配置独立 MariaDB 数据库）：

| Minecraft | 加载器 / Java | 源码分支 |
| --- | --- | --- |
| `1.20.1` | Forge `47.3.33+` / Java 17 | [forge/1.20.1](https://github.com/PixelMC-Projects/MemorialTitles/tree/forge/1.20.1) |
| `1.20.1` | Fabric / Java 17 | [fabric/1.20.1](https://github.com/PixelMC-Projects/MemorialTitles/tree/fabric/1.20.1) |
| `1.21.1` | Fabric / Java 21 | [fabric/1.21.1](https://github.com/PixelMC-Projects/MemorialTitles/tree/fabric/1.21.1) |
| `1.21.1` | NeoForge / Java 21 | [neoforge/1.21.1](https://github.com/PixelMC-Projects/MemorialTitles/tree/neoforge/1.21.1) |

- 各版本 JAR 与配套管理服务见 [Releases](https://github.com/PixelMC-Projects/MemorialTitles/releases)。

## 进阶文档

- [构建指南](BUILDING.md) · [第三方致谢](THIRD_PARTY.md)

---

<p align="center">
  原作者：<a href="https://github.com/PixelMC-Projects">zcpu · PixelMC</a> · 基于 <a href="LICENSE">Apache-2.0</a> 协议开源
</p>
