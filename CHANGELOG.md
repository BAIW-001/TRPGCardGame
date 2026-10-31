# CHANGELOG.md

# 《最后一班钟声》变更记录

本文件记录设计文档与工程实现的变更。任务完成后同步登记，未完成事项不得写入“已完成”。

## [0.1.6] — 2026-10-17 · 实现前状态审查（仅文档）

### 变更

- **装置完整度变量分离：** `seal_integrity` 仅表示剧情永久值；
  `seal_integrity_baseline` 是战斗开始时的只读快照；`battle_seal_integrity` 是战斗实例内当前值。
  战斗攻击/保护/稳定效果只读写 `battle_seal_integrity`；战斗结束丢弃临时值，
  剧情侧 `seal_integrity` 不被修改。结局判定只读取永久值。
- **唯一数值源：** `MINIMUM_OPERATIONAL_INTEGRITY` 的数值仍只在
  `docs/story/DEVICE_STATE_LEDGER.md` 定义；D1–D6 数值与结算未改。
- **`conflict_resolution` 生命周期：** S10 进入必须为 `UNDECIDED`；救援行动只写
  `PREP_EVACUATION_STARTED`；玩家确认选择时同一事务内校验 C 条件、计算 A/B 分档、
  写入枚举并锁定；读档/重复点击不重复结算；已确认选择不可改写；
  `UNDECIDED` 保底仅用于 S11 的错误恢复。

### 已知问题

- 本次仅收敛文档；实现时需在战斗实例、S10 事务与存档中落实上述生命周期。
- 其余遗留项：玩家恢复数值/事件、C 的两个线索→标记映射、D1/D4/D5 映射、
  `counterweight_wrench`/`felt_vibration`、隐藏事件阈值、术语同一性、原型数值与存档点绑定。

## [0.1.5] — 2026-10-17 · 结局规则闭合（仅文档）

### 新增与变更

- **S10 救援行动（新增设计）：** 「启动紧急疏散」消耗 1 时间、不设检定、需已取得控制台操作权；
  成功向 `prepared_flags` 写入 `PREP_EVACUATION_STARTED`；时间不足或已执行时不可用，
  A/B 仍可选，只是后果分档降低；不影响结局 C。
- **A/B 后果分档（原型规则）：** `device_ok`（`seal_integrity >= MINIMUM_OPERATIONAL_INTEGRITY`，
  永久值，等于算通过）与 `rescue_done`（`PREP_EVACUATION_STARTED`）各 +1；
  score 2/1/0 → 较好/中等/严重。唯一阈值来自台账，不读取战斗临时完整度，不重复计分。
- **统一结局判定：** `STORY_DESIGN.md` 8.4 成为进入条件、优先级、读取时机与无结局保护的唯一来源；
  A/B 不设线索门槛，C 保留五项条件；8.1–8.3、06、03、04、01、GAME 只引用。
- **防御性判定：** 多条件同时成立时按 `RECONSTRUCTION → BLOCKADE → EVACUATION`；
  `UNDECIDED` 按 A 保底并记录错误。正常流程由单值枚举保证互斥。

### 已知问题

- 救援成本 1、A/B 分档权重与防御性保底为原型/新增设计，待试玩验证。
- 结局 C 的两个线索→标记映射仍为推断；玩家恢复数值/事件、D1/D4/D5 映射、
  `counterweight_wrench`/`felt_vibration`、隐藏事件阈值、术语同一性、存档点绑定仍未解决。

## [0.1.4] — 2026-10-17 · 异常战斗结果复核（仅文档）

### 变更

- **`SURRENDER`**：保留为独立结果类型；结束战斗实例并返回 S09；时间/警戒后果沿用 7.4；
  **取消自动 D6**。其他失败后果不因取消 D6 而取消。
- **双方同时失去战斗能力**：按场景战斗目标优先判定（S09 为取得控制台操作权；
  敌人失去战斗能力不等于目标达成）；已达成 → `VICTORY`，否则 → `DEFEAT`；当回合结束实例。
  `VICTORY` 且玩家失控时附加 `playerIncapacitated`（仅交还），HP 保持 0，S10 不读 HP；
  恢复数值与恢复事件待设计。
- **统一来源**：结果类型→`COMBAT_RULES.md` 2.4；战后后果→`STORY_DESIGN.md` 7.4；
  D6→`DEVICE_STATE_LEDGER.md` 2.1。非 S09 战斗的 `DEFEAT`/`RETREAT` 不扣永久装置。

### 已知问题

- 玩家失去战斗能力后的恢复数值与恢复事件待设计。
- 其余遗留项：D1/D4/D5 映射、`counterweight_wrench`/`felt_vibration`、救援行动、
  A/B 后果分档、隐藏事件阈值、术语同一性、原型数值、存档点绑定。

## [0.1.3] — 2026-10-17 · 关键规则修补（仅文档）

### 变更

- **`maintenance_route_found`**：由 S06「搜索安全路线」检定成功写入；失败时关闭该行动
  （新增 `s06_safe_route_closed`），绕行不可用但谈判与战斗仍可推进。
- **S09 绕行**：新增机械 DC 12 判定（新增设计）；D2/D3 的触发条件、结算时机与防重写入
  `DEVICE_STATE_LEDGER.md` 2.2。
- **`pressure_system_critical`**：裁定为「暂未启用」。战斗内装置完整度归零只钳制到 0，
  不写持久剧情标记，不进入任何结局条件；只有未来明确的剧情事件才能写入。
- **异常战斗结果**：新增 `INTERRUPTED`、`SURRENDER`、`ENEMY_FLED` 三类结果；
  超时按 `DEFEAT`，同时失去战斗能力按目标达成情况判定。五类情况均在 `STORY_DESIGN.md` 7.4
  给出实例结束、时间代价、D6 与后续出口。
- **D6 结果表**：扩展为 `VICTORY` −5、`DEFEAT`/`RETREAT`/`SURRENDER` −10
  （其中 `SURRENDER` 已在 0.1.4 修订为不触发 D6）；
  `INTERRUPTED`/`ENEMY_FLED` 不触发；表外结果不结算。

### 已知问题

- 新增设计（S06 成功产出、绕行机械 DC 12、`SURRENDER` 的 D6 归类）待项目负责人复核与试玩
  （`SURRENDER` 的 D6 归类已在 0.1.4 修订）。
- 第一轮遗留的 D1/D4/D5 映射、`counterweight_wrench`/`felt_vibration` 获取路径、
  结局 A/B 的救援行动与分档阈值、隐藏事件阈值、术语同一性、原型数值与存档点绑定仍未解决。

## [0.1.2] — 2026-10-17 · 规则收敛（仅文档）

> 本次仅修改 Markdown 设计文档，未改动 Java、Gradle、测试或构建配置。

### 变更

- **战斗失败与撤退**：`STORY_DESIGN.md` 新增 7.4 作为唯一来源（VICTORY/DEFEAT/RETREAT 分类、
  战后时间代价 0/1/1、`enemy_alert +1`、返回 S09 的继续出口、未归类结果不结算）；
  `COMBAT_RULES.md` 9.1/9.2/9.3 改为引用，并修正 9.3 的装置交接口径（剧情侧基线 + 战斗内最低值）。
- **D6**：绑定 S09 最终冲突的战斗分支；按 VICTORY / DEFEAT / RETREAT 映射（见台账）；同一章节最多一次
  （`d6_settled`）；其他战斗不触发；不换算战斗内临时损伤（`DEVICE_STATE_LEDGER.md` 2.1）。
- **剧情编号**：弃用 `S07.3`、`S08.7`、`S09.4`、`S09.5.3` 作为正式引用；D2–D5 改用行动名，
  D1 保留「S07 检查灰雾失败」的建议映射。
- **时间归零**：定义零成本行动集、`EVT_TIME_ZERO_01`（`risk_level +1`）、逐项关闭表；
  S09/S10/S11 不因时间归零被阻断。
- **状态变量**：补全 `risk_level`、`enemy_alert`、`npc_trust_mare` 的初值、范围、增减与读取点；
  新增 `d6_settled`、`time_zero_processed`、`s09_negotiation_closed`、`s09_bypass_closed` 四个一次性标记。
- **结局**：A/B/C 由 `conflict_resolution` 单值枚举互斥判定；A/B 不设线索门槛；
  C 继续使用五项条件与剧情侧永久完整度。
- **唯一来源**：D20→`GAME_DESIGN.md`；战斗内临时装置→`COMBAT_RULES.md`；剧情永久装置→台账；
  状态/标记→`06_STATE_AND_FLAGS.md`；结局→`STORY_DESIGN.md`；`MINIMUM_OPERATIONAL_INTEGRITY`
  只在台账定义一次。

### 已知问题

- `maintenance_route_found` 没有写入动作，S09 绕行与 D2/D3 在补齐前不可达（已在 0.1.3 解决）。
- `pressure_system_critical` 的持久性、未归类战斗结果、`counterweight_wrench` / `felt_vibration`
  的获取路径、结局 A/B 的救援行动标记、隐藏事件阈值、术语同一性与原型数值平衡仍待确认。
  （`pressure_system_critical` 与异常战斗结果已在 0.1.3 处理。）
  （结局 A/B 的救援行动已在 0.1.5 处理。）

## [0.1.1] — 2026-10-13 · 设计一致性修订（仅文档）

> 本次修订只涉及文档与一个空目录，未修改任何 Java 代码、未改动 Gradle 配置，
> 工程构建版本号仍为 0.1.0。

### 变更

- **属性与检定**：确认保留察觉、交涉、学识、机械四项属性，不新增属性。`STORY_DESIGN.md` 中六处原
  「调查」检定按确认结果归属：核对账目→学识、搜查工作台→察觉、查阅记录→学识、搜索安全路线→察觉、
  检查事故现场→察觉、检查疏散闸门→机械；**DC 与时间成本未改动**。
  `GAME_DESIGN.md` 3.1 补入初始原型属性值（察觉 14 / 交涉 12 / 学识 12 / 机械 10）并标注为待平衡配置。
- **战斗装置损伤**：明确战斗内 `seal_integrity` 为临时状态（变量名已在 0.1.6 分离为
  `battle_seal_integrity`）——战斗开始时记录战前基线，战斗中损伤即时生效，
  战斗结束后恢复基线，不写入剧情永久状态；战斗失败的持久后果必须由独立规则定义。
  同步 `COMBAT_RULES.md` 7.3、`GAME_DESIGN.md` 6.8、`ALGORITHM.md` 3.4。
- **存档范围**：`ARCHITECTURE.md` 10.5 明确快速存档/快速读档属于第一章范围，实现顺序排在基础存档系统之后。
- **算法口径**：`ALGORITHM.md` 同步「单回合多次出牌已允许」（以 `COMBAT_RULES.md` 3.3 为准）。

### 新增

- `docs/story/DEVICE_STATE_LEDGER.md`：剧情侧永久装置损伤唯一台账（D1–D6 数值、来源、防重规则、未决问题）。
- `docs/story/01_STORY_BIBLE.md`：故事圣经（已批准设计的汇总，不新增剧情事实）。
- `docs/story/03_BRANCH_FLOW.md`：S00–S11 节点表、流程图、存档点与时间预算核算。
- `docs/story/04_CLUE_LEDGER.md`：C01–C10 线索台账（区分「明示」与「推断（待确认）」的获取路径）。
- `docs/story/06_STATE_AND_FLAGS.md`：统一状态与标记清单。

### 修复

- 删除 `COMBAT_RULES.md` 对不存在的 `STORY_SCRIPT.md` / `STORY_SCRIPT_PART2.md` 的失效引用；
  原表数值逐字迁入 `DEVICE_STATE_LEDGER.md`，**未修改任何数值**。
- 音频事件命名统一为 `*_ambient_start`（`clockwork_ambience_start` → `clockwork_ambient_start`）。
- 删除仓库根目录的空目录 `game/`（删除前确认：空目录、无用户数据、未被 Git 跟踪）。

### 已知问题

- 战斗失败的持久后果规则、`pressure_system_critical` 的持久性、装置台账 `D6` 的取值条件、
  子编号节点映射、`counterweight_wrench` / `felt_vibration` 的获取路径、谈判与绕行的具体代价、
  隐藏事件阈值、线索状态达成条件等仍未定义，已登记在 `TODO.md` 与各 `docs/story/` 文档的「待确认问题」中。
- `docs/story/02_CHAPTER_SCRIPT.md` 与 `05_DIALOGUE_AND_EVENTS.md` 按确认后的排期暂缓。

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
