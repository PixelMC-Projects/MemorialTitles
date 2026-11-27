# MemorialTitles · 纪念称号

[中文](#中文) · [English](#english)

支持版本 / Supported targets

| Minecraft | Loader / Java | Branch |
| --- | --- | --- |
| 1.20.1 | Forge 47.3.33+ / 17 | [forge/1.20.1](https://github.com/PixelMC-Projects/MemorialTitles/tree/forge/1.20.1) |
| 1.20.1 | Fabric / 17 | [fabric/1.20.1](https://github.com/PixelMC-Projects/MemorialTitles/tree/fabric/1.20.1) |
| 1.21.1 | Fabric / 21 | [fabric/1.21.1](https://github.com/PixelMC-Projects/MemorialTitles/tree/fabric/1.21.1) |
| 1.21.1 | NeoForge / 21 | [neoforge/1.21.1](https://github.com/PixelMC-Projects/MemorialTitles/tree/neoforge/1.21.1) |

客户端与服务端使用同一目标版本；Fabric 需要 Fabric API。各版本 JAR 与配套 Manager 服务见 [Releases](https://github.com/PixelMC-Projects/MemorialTitles/releases)。
Use the same target on server and clients; Fabric also requires Fabric API. Matching mod and Manager service assets are available in [Releases](https://github.com/PixelMC-Projects/MemorialTitles/releases).


## 中文

为玩家收藏值得纪念的称号，并在头顶、聊天和 TAB 中展示。

### 功能

- 支持分段颜色、渐变和文字样式，可用资源包自定义菜单图标。
- 网页详情可编辑玩家卡片的徽章、稀有度和柔和主题，在深浅管理外观中实时预览玩家卡片；原有文字颜色和 CustomModelData 独立保留。
- 可选 PixelMC-Hub 接入仅提供本人可见图鉴、佩戴、展示隐私和显示位置；获取说明不自动生成成就规则。
- 每人同时佩戴一个称号，可独立选择头顶、聊天和 TAB 的显示位置。
- 收藏公开与佩戴展示分开设置，保留玩家的隐私选择。
- 网页管理台支持编辑、批量发放、撤销和查看持有人；提供在线 / 离线分类、全量排序和分类计数。
- 支持首登纪念奖励；进服后的通知延迟发送，离线通知会保留。
- 跨存档保存收藏，支持逐项撤回、资料清理和备份。

### 使用

适用于 Minecraft **1.20.1 / Forge**，服务端和客户端均需安装，需要 MariaDB。

玩家使用 `/mt` 打开菜单；快捷键默认未绑定。未佩戴称号会定时提醒，可用 `/mt reminder off` 永久关闭，`/mt reminder on` 重新开启。管理员使用网页管理台，也可通过指令管理。可独立运行，或接入 PixelMC Manager。

### 部署

独立运行：

1. 准备 MariaDB：创建 `utf8mb4` 的专用数据库和账号，授予该库建表、改表及读写权限。
2. 客户端和 Forge 服务端均安装模组。首次启动生成配置后正常关服，填写 `config/memorialtitles/server.json` 的 `database.url`、`database.user`、`database.password` 和可写的 `backups` 路径，保持 `mode` 为 `database`。下方有配置示例。
3. 在 `config/memorialtitles/web.json` 设置 `enabled: true`、`bind: "0.0.0.0"` 和网页 `port`（默认 `18765`），并在面板 / Docker 映射该端口。直接使用 IP 时 `publicUrl` 可留空；使用域名或反向代理时填实际网页根地址。
4. 重新开服，等待数据库连接成功，并让管理员玩家至少成功进服一次。在**真实服务端控制台**执行 `mtconsole grant 玩家名或UUID`，再执行 `mtconsole web-user 玩家名或UUID 网页用户名`；控制台会显示生成的初始密码。
5. 打开 `http://服务器IP:网页端口`，使用刚创建的网页账号登录。需要重置密码时，在控制台使用 `mtconsole web-password 网页用户名`。

接入 **PixelMC Manager 0.6.0+** 时，安装配套 Manager Forge 模组与常驻网页服务，将 `server.json` 的 `mode` 改为 `manager`，并配置 `config/pixelmcmanager-bridge.json`。网页登录、全局玩家身份、头像与统一备份由 Manager 管理；未拥有称号的已知玩家也会显示。称号、收藏与隐私偏好仍跨存档保留。账号与数据源配置见 [Manager 部署说明](https://github.com/PixelMC-Projects/pixelmcmanager-forge/blob/mc-1.20.1/manager-service/README.md)。

升级至 Forge 1.20.1 本地候选 **0.5.0-hub.3** 前先完整备份，正常关服后同步替换服务端与客户端 JAR。独立模式保留原配置和数据库即可。旧 Manager 分库部署需先迁移到**新的统一数据库**，核对玩家、收藏、领奖、通知与撤回记录后再切换配置；保留原库以便回滚，不能只改数据库地址。先更新配套网页服务，再更新游戏模组。本版本要求新旧两端一起升级。

Manager 模式只在可信的真实登录时检查奖励，每个奖励称号凭领奖记录领取一次；更换奖励后，老玩家下次登录也可领取。迁移目录和读取页面不会发放奖励。称号页的资料清理只处理称号数据，保留全局身份、头像与其他插件资料；操作仍可按冲突检查逐项撤回。


Forge 1.20.1 的 0.5.0-hub.3 本地候选修正远程模式称号变更后的列表刷新；隔离运行测试观察到 TAB 5.2.1 和原版列表网络回包，佩戴者与观察者均收到佩戴和隐藏更新。其他加载器须分别核对；尚未部署或完成人工实游验收。

## English

Collect memorable player titles and display them above names, in chat, and in the player list.

### Features

- Create colored, gradient, and styled titles, with resource-pack support for menu icons.
- Edit card badges, rarity and soft themes with a live web preview; rich text and CustomModelData remain independent.
- Optional PixelMC-Hub access exposes only the player’s visible catalogue, equipment, display privacy and positions. Acquisition text does not create achievement rules.
- Wear one title at a time and choose its visibility above the name, in chat, and in TAB.
- Control collection privacy separately from equipped-title visibility.
- Edit titles, grant or revoke them in batches, and browse holders through the web console, with online/offline categories, complete-set sorting, and category totals.
- Offer first-join rewards, delay join-time notices, and retain notifications for offline players.
- Preserve collections across worlds, with selective undo, profile cleanup, and backups.

### Usage

For Minecraft **1.20.1 / Forge**. Install on both the server and clients; MariaDB is required.

Players open the menu with `/mt`; the optional keybind is unbound by default. Unequipped-title reminders can be permanently disabled with `/mt reminder off` and re-enabled with `/mt reminder on`. Administrators use the web console or commands. Run it independently or connect it to PixelMC Manager.

### Deployment

Standalone mode:

1. Create a dedicated MariaDB database using `utf8mb4` and an account permitted to create/alter tables and read/write that database.
2. Install the mod on clients and the Forge server. Start once to generate configuration, then stop normally. Set `database.url`, `database.user`, `database.password` and a writable `backups` path in `config/memorialtitles/server.json`; keep `mode` set to `database`. See the example below.
3. In `config/memorialtitles/web.json`, set `enabled: true`, `bind: "0.0.0.0"` and the web `port` (default `18765`). Map/open that port in your panel or Docker setup. Leave `publicUrl` empty for direct IP access, or set the actual root URL for a domain/reverse proxy.
4. Restart the server, wait for its database connection, and have the administrator join successfully once. In the **actual server console**, run `mtconsole grant PlayerNameOrUUID`, then `mtconsole web-user PlayerNameOrUUID WebUsername`. The console prints the generated initial password.
5. Visit `http://SERVER_IP:WEB_PORT` and sign in with that account. Reset its password with `mtconsole web-password WebUsername` in the server console when needed.

For **PixelMC Manager 0.6.0+**, install the matching Forge mod and independent web service, set `mode` to `manager` in `server.json`, and configure `config/pixelmcmanager-bridge.json`. Manager owns web authentication, the global player directory, avatars and coordinated backups. Known players appear even with no titles; title collections and privacy preferences remain global across worlds. See the [Manager deployment guide](https://github.com/PixelMC-Projects/pixelmcmanager-forge/blob/mc-1.20.1/manager-service/README.md) for accounts and data-source setup.

Before upgrading to the Forge 1.20.1 local candidate **0.5.0-hub.3**, make a complete backup, stop normally and replace the server and client JARs together. Standalone deployments retain their existing configuration and database. Legacy Manager deployments with separate databases must migrate into a **new unified database**, verify player, collection, receipt, notification and undo records, then switch configuration. Keep source databases for rollback; changing only the database URL is insufficient. Update the matching web service before the game mods.

In managed mode, rewards require a trusted real login and can be claimed once per reward title. Existing players may claim a newly selected reward on their next login. Directory migration and page reads never issue rewards. Title-profile cleanup affects title records while retaining the global identity, avatar and other modules; selective undo continues to check conflicts.


The Forge 1.20.1 local candidate 0.5.0-hub.3 corrects player-list refresh after remote title changes. Isolated runtime tests observed equip and hide packets for both wearer and observer with TAB 5.2.1 and the vanilla player list. Other loaders require separate verification; deployment and manual gameplay acceptance are pending.

### Configuration example / 配置示例

`config/memorialtitles/server.json`:

```json
{
  "database": {
    "url": "jdbc:mariadb://DATABASE_HOST:3306/memorialtitles",
    "user": "memorialtitles",
    "password": "CHANGE_ME"
  },
  "backups": "memorialtitles-data/backups",
  "mode": "database"
}
```

替换数据库地址和密码；数据库在另一个容器时，使用可达的数据库容器名。备份目录应持久保存。
Replace the database host and password. For a separate database container, use its reachable container/service name. Keep the backup directory on persistent storage.

---

原作者 / Original author: [zcpu · PixelMC](https://github.com/zcpu954861).

[Apache-2.0](LICENSE) · [NOTICE](NOTICE).
按许可证保留版权、许可与署名声明，并对修改文件标注变更。
Retain copyright, license, and attribution notices, and identify modified files as required by the license.
