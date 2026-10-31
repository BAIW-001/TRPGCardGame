# TRPGCardGame《最后一班钟声》

Java + LibGDX 桌面端单人 TRPG 工程。

**当前阶段：阶段 2「建立 Java + LibGDX 工程」已完成。** 工程可以构建、可以启动、测试框架可用，
但**尚未实现任何游戏系统**：目前只有启动占位界面，用于验证窗口创建、Scene2D 渲染、输入响应与资源释放。

> 本项目采用文档驱动开发。开始任何修改前，请先阅读 `DEVELOPMENT_RULES.md`，
> 以及任务相关的设计文档：`PROJECT.md`、`GAME_DESIGN.md`、`STORY_DESIGN.md`、
> `COMBAT_RULES.md`、`ALGORITHM.md`、`ARCHITECTURE.md`、`TODO.md`。

---

## 1. 环境要求

| 项目 | 要求 | 说明 |
|---|---|---|
| 操作系统 | Windows 10/11 64 位 | 第一版主要运行目标 |
| JDK | 17（LTS） | 工程通过 Gradle Java Toolchain 指定 `languageVersion = 17`，不依赖本机默认 `JAVA_HOME` |
| Gradle | 由仓库内的 Wrapper 提供（8.13） | 不需要本机安装 Gradle，使用 `gradlew.bat` |
| 网络 | 首次构建需要访问 Maven Central | 下载 LibGDX、LWJGL 与 JUnit 依赖；之后可离线增量构建 |

本工程实际验证环境：Windows 11 64 位、Oracle JDK 17.0.12+8-LTS（`C:\Program Files\Java\jdk-17`）、
Gradle Wrapper 8.13。

**关于 JDK：** 若本机只有 JDK 8 且无法被 Gradle 检测到 JDK 17，toolchain 解析会失败。
推荐把 `JAVA_HOME` 指向 JDK 17：

```powershell
$env:JAVA_HOME = 'C:\Program Files\Java\jdk-17'
$env:PATH = "$env:JAVA_HOME\bin;$env:PATH"
```

本机实测：即使 Gradle 守护进程运行在 JDK 8 上，只要系统里存在可被自动检测的 JDK 17，
编译仍会使用 JDK 17（产物 class 文件主版本为 61）。此时 Gradle 会提示
「Executing Gradle on JVM versions 16 and lower has been deprecated」——这是环境提示，不是工程脚本问题。

---

## 2. 技术选型与版本

版本集中定义在根 `build.gradle` 的 `ext` 块中，便于统一升级。

| 依赖 | 版本 | 选择理由 |
|---|---|---|
| JDK | 17（LTS） | 本机可用的最新 LTS；LibGDX 1.13.5 与 Gradle 8.13 均支持。未使用本机默认的 JDK 8 作为目标版本，避免以此为基线。 |
| Gradle | 8.13 | 通过 Wrapper 固定，保证任何机器上使用同一版本；支持 Java Toolchain、JUnit Platform 与构建缓存。未直接使用更新的 Gradle 9 主版本，以规避未经本项目验证的工具链行为变化。 |
| LibGDX | 1.13.5 | 查询 Maven Central 元数据后确定的 1.13.x 系列最新补丁版本。`1.14.2` 虽为当前最新发布版，但属于未经本项目验证的 API/行为变更，本次不使用；如需升级应单独评估。 |
| JUnit | Jupiter 5.14.4（由 `org.junit:junit-bom` 统一版本） | Gradle 8.13 对 JUnit Platform 5.x 支持成熟。未选用需要更新平台工具的 JUnit 6.x。 |
| 图形/窗口后端 | `gdx-backend-lwjgl3` + `gdx-platform:natives-desktop` | LibGDX 标准桌面端后端。 |

未引入其他框架、脚本语言或原生库；GDScript、Python 均未参与游戏运行。

---

## 3. 目录结构

```text
TRPGCardGame/
├── PROJECT.md / GAME_DESIGN.md / STORY_DESIGN.md / COMBAT_RULES.md
├── ALGORITHM.md / ARCHITECTURE.md / DEVELOPMENT_RULES.md / TODO.md
├── README.md / CHANGELOG.md
├── assets/                      运行资源；同时是桌面端运行的工作目录
│   ├── data/config/game_info.json   当前唯一真实使用的配置数据
│   ├── data/cards|enemies|story/    空占位目录（等对应系统实现）
│   ├── images/backgrounds|characters|cards|icons|ui/
│   ├── audio/music|sfx|ambience/
│   └── fonts/
├── core/                        游戏规则、状态、界面与核心服务（java-library 模块）
│   └── src/main/java/game/
│       ├── MainGame.java            应用入口（ARCHITECTURE.md 5.1）
│       ├── config/                  配置与启动参数
│       └── screen/                  界面层（Scene2D）
├── lwjgl3/                      桌面端启动模块（application 模块）
│   └── src/main/java/game/lwjgl3/Lwjgl3Launcher.java
├── docs/story/                  故事设计文档（01_STORY_BIBLE、03_BRANCH_FLOW、
│                               04_CLUE_LEDGER、DEVICE_STATE_LEDGER、06_STATE_AND_FLAGS）
├── docs/combat|algorithm|technical/   设计补充文档（当前为空占位目录）
├── gradle/wrapper/、gradlew、gradlew.bat
├── settings.gradle、build.gradle、gradle.properties、.gitignore
└── core/src/test/java/game/     自动化测试
```

包结构依据 `ARCHITECTURE.md`「四、分层架构」。后续按职责逐步增加包：`model`、`story`、`combat`、
`algorithm`、`save`、`audio`、`assets`、`ui`、`util`。当前**只创建了真正有实现的类**，
没有提前建立空类占位。

---

## 4. 构建与测试

全部命令在工程根目录执行（`D:\TRPGCardGame`）。

```powershell
# 完整构建（编译 + 测试 + 打包）
.\gradlew.bat build

# 仅运行自动化测试
.\gradlew.bat :core:test

# 查看 Java toolchain 检测结果
.\gradlew.bat -q javaToolchains

# 测试报告
#   core\build\reports\tests\test\index.html
```

已实际执行并验证（2026-10-11）：

| 命令 | 真实结果 |
|---|---|
| `.\gradlew.bat build` | `BUILD SUCCESSFUL`，11 个任务；产出 `core.jar`、`lwjgl3.jar`、`lwjgl3-0.1.0.zip/tar` |
| `.\gradlew.bat :core:test` | 9 个测试全部通过（`GameInfoTest` 4 个、`StartupOptionsTest` 5 个），0 失败 0 错误 0 跳过 |
| `.\gradlew.bat :lwjgl3:run --args=--smoke-test` | 窗口创建成功（1280x720），3 秒后自行关闭，退出码 0 |
| `.\gradlew.bat :lwjgl3:installDist` + `lwjgl3\build\install\lwjgl3\bin\lwjgl3.bat --smoke-test` | 在任意工作目录启动成功，退出码 0（验证 assets 已被打进 jar） |

当前测试覆盖范围：配置数据解析与校验（含真实 `assets/data/config/game_info.json` 的 UTF-8 解码）、
启动参数解析。**尚未测试任何游戏规则**——检定、时间、线索、战斗、算法、存档等系统都还没有实现，
因此没有对应测试。

---

## 5. 运行桌面端

```powershell
# 正常启动游戏窗口（在 assets/ 作为工作目录下运行）
.\gradlew.bat :lwjgl3:run

# 工程启动自检：窗口打开 3 秒后自动关闭，用于验证启动与退出流程
.\gradlew.bat :lwjgl3:run --args=--smoke-test

# 指定自检运行秒数
.\gradlew.bat :lwjgl3:run --args=--smoke-test-seconds=5

# 打包成可独立运行的目录（含启动脚本与内置资源）
.\gradlew.bat :lwjgl3:installDist
lwjgl3\build\install\lwjgl3\bin\lwjgl3.bat
```

启动参数（`game.config.StartupOptions`）：

| 参数 | 作用 |
|---|---|
| `--smoke-test` | 启动后自动关闭窗口，用于工程启停验证（会同时关闭音频设备初始化） |
| `--smoke-test-seconds=<秒>` | 自定义自动关闭前的秒数，隐含开启 `--smoke-test` |

正常关闭方式：点击窗口关闭按钮、点击界面中的 Exit 按钮，或按 `ESC`。
应用退出时会释放 Screen、字体与纹理资源（见 `MainGame.dispose()`）。

---

## 6. 配置与资源

`assets/data/config/game_info.json` 是当前唯一真实使用的数据文件，由启动流程读取：

```json
{
  "projectName": "TRPGCardGame",
  "gameTitle": "最后一班钟声",
  "gameTitleLatin": "The Last Bell",
  "version": "0.1.0",
  "stage": "Phase 2 - project skeleton"
}
```

`projectName`、`gameTitle`、`version` 为必需字段，缺失或为空会直接报错，
避免静默使用错误配置。资源命名与放置规则见 `assets/README.md`。

---

## 7. 当前已实现 / 尚未实现

**已实现（仅工程骨架）：**

- Gradle 多模块结构（`core` + `lwjgl3`）与版本锁定。
- Java 17 toolchain、UTF-8 编译、JUnit Platform 测试任务。
- 桌面端入口 `game.lwjgl3.Lwjgl3Launcher`、应用入口 `game.MainGame`。
- 配置加载与校验 `game.config.GameInfo`、启动参数 `game.config.StartupOptions`。
- Scene2D 占位界面 `game.screen.PlaceholderScreen`：显示工程标识、退出按钮、ESC 退出。
- `.gitignore`、`assets/` 与 `docs/` 目录骨架、自动化测试。

**尚未实现：** 剧情节点与事件、D20 检定、时间与隐藏事件、线索系统、卡牌战斗、推荐算法、
存档与读档、音频管理、正式 UI 与任何正式美术资源。这些按 `TODO.md` 的阶段顺序推进。

`docs/story/` 下的文档只是已批准设计的汇总与台账，**不代表这些系统已经在游戏中实现**。

---

## 8. 已知限制

1. **占位界面不是游戏界面。** 它只用于工程验证，不含任何玩法。
2. **中文字形尚未接入。** 内置位图字体只有西文字形，因此占位界面文本使用英文，
   中文标题只写入日志。中文界面需要引入具备明确许可的中文字体（位图字体或 FreeType）。
3. **Windows 控制台可能显示乱码。** 日志是 UTF-8，而控制台代码页可能是 936；
   这只是显示问题，配置文件本身由测试确认能正确按 UTF-8 解码。
4. **音频尚未接入。** 仅在 `--smoke-test` 下关闭音频设备初始化，正常运行时保持 LibGDX 默认音频配置。
5. **未做窗口关闭按钮的人工点击验证。** 退出流程通过 `--smoke-test` 自动退出与 Exit 按钮/ESC 的实现覆盖，
   尚未由人工手动点击标题栏关闭按钮验证。
6. 设计文档中仍然存在的冲突与未决问题记录在 `TODO.md` 末尾的「文档冲突与未决问题」一节。
   2026-10-13 的设计一致性修订已解决属性归属、战斗内装置损伤口径与失效引用三类问题；
   其余待确认项（战斗失败持久后果规则、子编号节点对应关系等）仍需项目负责人裁定。

---

## 9. Git 约定

- 已初始化 Git 仓库，默认分支 `main`。
- 提交信息使用 `feat:` / `fix:` / `test:` / `docs:` / `chore:` 前缀（`DEVELOPMENT_RULES.md` 11.3）。
- 提交前确认工作区差异：不提交 `build/`、`.gradle/`、IDE 配置与本机私有路径。
- 未经批准不得执行强制推送、历史重写或破坏性清理。
