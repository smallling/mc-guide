# MC Guide

面向 Minecraft Java 版的 Fabric 客户端指导助手。当前版本仅初始化客户端入口，加载成功后日志会出现 `MC Guide initialized`。暂未添加游戏内提示。

## 设计与开发计划

- [开发计划与验收标准](docs/roadmap.md)列出每周交付内容、试玩场景和发布条件。
- [生存主线设计](docs/gameplay-guide.md)说明如何按玩家进度实时推荐下一步，覆盖开局、遇险恢复、自由探索和击败末影龙。
- [进阶工程设计](docs/advanced-projects.md)单独规划刷怪塔、刷铁机和红石教学。只有玩家主动选择“追踪工程”才切换屏幕提示。

## 开发环境

目标版本为 Minecraft 1.21.1、Fabric Loader 0.16.14、JDK 21。构建使用 Gradle Wrapper 8.12.1 和 Fabric Loom 1.9.2。当前入口不依赖 Fabric API。

- **GitHub Codespaces** 在仓库的 Code 菜单中创建 Codespace，容器会自动执行首次构建。首次下载依赖需要联网。
- **本地开发** 安装 JDK 21 后，在项目根目录执行 `./gradlew build`。Windows 使用 `gradlew.bat build`。
- **调试** 在有图形界面的开发机运行 `./gradlew runClient`，检查 `run/logs/latest.log` 中的初始化消息。

构建产物位于 `build/libs/mc-guide-0.1.0.jar`。将它放入对应 Fabric 客户端的 `mods` 目录即可加载。无需在服务端安装。
