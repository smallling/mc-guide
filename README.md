# MC Guide

面向 Minecraft Java 版 1.21.1 的中文 Fabric 客户端生存手册。左上角给出当前的一步，按 **G** 打开详情、切换目标或隐藏提示。规则在本机运行，不代替玩家操作游戏。

## 安装和试玩

1. 使用 Java 21 和 Minecraft Java 版 1.21.1，安装 Fabric Loader 0.16.14 或更高兼容版本。
2. 将对应 **1.21.1** 的 [Fabric API](https://modrinth.com/mod/fabric-api/versions?g=1.21.1) 和 `mc-guide-0.2.0.jar` 放进客户端 `mods` 目录。只保留一份 MC Guide。无需在服务端安装。
3. 进入原版单人生存，等背包同步。拿到石镐后应直接开始找铁。背包有 2 块铁锭、1 块粗铁和煤炭时对准熔炉，应该只提示补烧 1 块。
4. **G** 和 **Esc** 都能关闭手册。按键冲突可在游戏控制设置里重绑。选择“自由探索”保留允许的危险提醒，打开“完全静默”隐藏全部提示。

当前开发版覆盖开局、工具、手工合成、铁器、盾牌、过夜、食物、缺氧、连续受伤、燃烧和重生。客户端看不到的库存或配方需要玩家确认。单人记录存放在 `config/mcguide/`，多人仅保留本次连接的状态。删除模组即可停用，不修改世界文件。

## 设计与开发计划

- [开发计划与验收标准](docs/roadmap.md)列出每周交付内容、试玩场景和发布条件。
- [生存主线设计](docs/gameplay-guide.md)说明如何按玩家进度实时推荐下一步，覆盖开局、遇险恢复、自由探索和击败末影龙。
- [进阶工程设计](docs/advanced-projects.md)单独规划刷怪塔、刷铁机和红石教学。只有玩家主动选择“追踪工程”才切换屏幕提示。

## 开发环境

开发环境使用 Minecraft 1.21.1、Fabric Loader 0.16.14、Fabric API 0.116.5+1.21.1、JDK 21、Gradle Wrapper 8.12.1 和 Fabric Loom 1.9.2。

- **GitHub Codespaces** 在仓库的 Code 菜单中创建 Codespace，容器会自动执行首次构建。首次下载依赖需要联网。
- **本地开发** 安装 JDK 21 后，在项目根目录执行 `./gradlew build`。Windows 使用 `gradlew.bat build`。
- **调试** 在有图形界面的开发机运行 `./gradlew runClient`，检查 `run/logs/latest.log` 中的初始化消息。

- **自动测试** 运行 `./gradlew test` 检查规则和本地存档。在有 OpenGL 的图形环境中运行 `./gradlew -PguideSmoke runSmoke`，独立测试模组将在 `build/guide-smoke/` 创建新的单人测试世界、检查提示和 G 键并输出截图。不会使用玩家的游戏目录。

构建产物位于 `build/libs/`。将正式重映射的 JAR 放入客户端即可。测试入口不会被打进发布包。
