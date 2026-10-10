# CHANGELOG.md

# 《最后一班钟声》变更记录

本文件记录设计文档与工程实现的变更。任务完成后同步登记，未完成事项不得写入“已完成”。

## [0.1.0] — 2026-10-11

### 新增

- **工程骨架**：Gradle 多模块结构 `core`（游戏规则与界面）+ `lwjgl3`（Windows 桌面端启动），
  依据 `ARCHITECTURE.md` 的模块划分；未拆分更多子模块。
- **构建配置**：根 `build.gradle` 统一锁定 Java 17 toolchain、UTF-8 编译、Maven Central 仓库与依赖版本；
  `core` 使用 `java-library`，`lwjgl3` 使用 `application` 插件与 `game.lwjgl3.Lwjgl3Launcher` 主类。
- **Gradle Wrapper 8.13**：仓库自带 `gradlew.bat`，不依赖本机安装 Gradle。
- **桌面端启动模块**：`game.lwjgl3.Lwjgl3Launcher`，配置 1280x720 窗口、垂直同步与 60 FPS 前台帧率。
- **应用入口**：`game.MainGame`，负责加载配置、创建初始 Screen、退出时释放资源。
- **配置模块**：`game.config.GameInfo`（解析并校验 `assets/data/config/game_info.json`）、
  `game.config.StartupOptions`（命令行启动参数，含 `--smoke-test` 启停自检）。
- **占位界面**：`game.screen.PlaceholderScreen`，使用 Scene2D（`Stage` + `FitViewport` + `Table`）
  显示工程标识与阶段信息，提供 Exit 按钮与 ESC 退出；明确标注为占位界面。
- **资源目录骨架**：`assets/data/{cards,enemies,story,config}`、`assets/images/*`、
  `assets/audio/{music,sfx,ambience}`、`assets/fonts`，以及 `docs/{story,combat,algorithm,technical}`。
- **工程配置数据**：`assets/data/config/game_info.json`（工程名、中英文游戏名、版本、当前阶段）。
- **自动化测试**：`GameInfoTest`（含对真实配置文件的解析与 UTF-8 解码校验）、`StartupOptionsTest`，共 9 个测试。
- **工程文档**：`README.md`（环境要求、版本选择理由、构建/运行/测试命令、已知限制）、
  `assets/README.md`（资源目录职责与素材许可要求）、`.gitignore`、本 `CHANGELOG.md`。
- **Git 仓库**：初始化仓库并使用 `main` 分支，创建首个工程提交。

### 变更

- `TODO.md`：阶段 2 各任务在通过实际验证后标记为完成，并新增「文档冲突与未决问题」记录章节。

### 修复

- 无（本次为首次初始化，无可修复的历史问题）。

### 已知问题

- 中文字形未接入：内置位图字体无 CJK 字形，占位界面使用英文文本，中文标题仅写入日志。
- 窗口关闭按钮的人工点击验证尚未执行（自动退出与界面按钮退出流程已验证）。
- 设计文档冲突与未决问题已记录在 `TODO.md`，尚未由项目负责人裁定：
  `COMBAT_RULES.md` 引用了不存在的 `STORY_SCRIPT.md` 与子编号节点（如 `S07.3`）；
  `STORY_DESIGN.md` 使用了未在属性体系中定义的「调查」属性；`docs/story/` 下的故事设计文档尚未编写。
- 仓库根目录存在空目录 `game/`，`ARCHITECTURE.md` 未定义该目录，用途待确认。
