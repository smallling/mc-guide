# MC Guide

面向 Minecraft Java 版的 Fabric 客户端指导助手。当前版本仅初始化客户端入口，加载成功后日志会出现 `MC Guide initialized`。暂未添加游戏内提示。

## 开发环境

目标版本为 Minecraft 1.21.1、Fabric Loader 0.16.14、JDK 21。构建使用 Gradle Wrapper 8.12.1 和 Fabric Loom 1.9.2。当前入口不依赖 Fabric API。

- **GitHub Codespaces** 在仓库的 Code 菜单中创建 Codespace，容器会自动执行首次构建。首次下载依赖需要联网。
- **本地开发** 安装 JDK 21 后，在项目根目录执行 `./gradlew build`。Windows 使用 `gradlew.bat build`。
- **调试** 在有图形界面的开发机运行 `./gradlew runClient`，检查 `run/logs/latest.log` 中的初始化消息。

构建产物位于 `build/libs/mc-guide-0.1.0.jar`。将它放入对应 Fabric 客户端的 `mods` 目录即可加载。无需在服务端安装。
