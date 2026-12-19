# ActionCoordinator 与 EventPublisher 现有代码差异审查

> 审查日期：2026-12-19
> 审查基线：`main`，HEAD `8bd2538`，并包含当前工作区全部未提交修改与未跟踪文件
> 依据规格：`docs/technical/ActionCoordinator_EventPublisher_Technical_Spec.md`

> **历史状态声明：** 本报告保留的是技术规格 v1.1 与 Implementation Blockers Resolution v1.1 发布前的只读代码差异快照。下文对 D-03、D-05、D-06、D-07 的“需要确认”以及对该时点尚无 `GameSession` 等描述，不代表最新设计状态；设计收敛结果以 `ActionCoordinator_EventPublisher_Technical_Spec.md` v1.1 为准。代码实现状态仍需通过新的代码审查确认，不能把“设计已收敛”写成“代码已实现”。

## 0. 设计状态与代码状态

| 项目 | 最新设计状态 | 本报告记录时点的代码状态 |
|---|---|---|
| D-01 旧架构文档同步 | 相关职责已收敛，并已在本次文档统一任务中同步 `ARCHITECTURE.md` 的相关章节 | 当时 `ARCHITECTURE.md` 仍使用旧 `TimeManager`/`ClueManager` 口径 |
| D-02 统一状态入口 | 普通行动由 `ActionEffectApplier` 提交；最终选择由独立受保护入口管理 | `StoryState` 仍有公开可变方法；目标应用器/FinalDecisionService 不存在 |
| D-03 GameSession 与会话生命周期 | 已收敛；包含 active/closed、幂等关闭和两阶段替换 | 没有 `GameSession` |
| D-04 Action 模型 | 已收敛主要模型；`AbilityValues` 的正式数值合法上限仍缺正式定义 | 没有 Action 类型 |
| D-05 检定失败扣时 | 已收敛；成功和失败均支付动态解析后的总成本 | 没有 Action 执行链 |
| D-06 诊断出口 | 已收敛至 `EventDiagnosticSink` 与故障处理器 | 没有事件发布器或诊断 sink |
| D-07 owner-thread | 已收敛；协调器和发布器都强制 owner thread | 没有对应类型 |
| 目标组件实现 | 事件、会话、Action、FinalDecision 均为后续分阶段目标 | C 类组件仍尚未实现 |

下列第 1 至第 11 节保留原审查结论、路径、A/B/C/D 分类与测试事实；其中关于“待确认”的措辞应结合本声明阅读。

## 1. 审查结论

当前项目尚未实现本规格中的 `ActionCoordinator`、行动定义与效果处理链路，也没有实现项目自定义的 `EventPublisher`。现有代码中不存在 `ActionRequest`、`ActionDefinition`、`ActionRegistry`、`ActionEffect`、`ActionPreview`、`ActionResult`、`ActionCompletedEvent`、`GameEvent` 或 `EventListener<T>`。

已有规则服务可以作为后续实现的稳定基础：

- `CheckService` 已提供可注入骰点源、参数预验证、纯计算和完整检定结果。
- `TimeManager` 已改为无状态计算服务，不保存剩余时间，也不依赖 `StoryState`。
- `StoryState` 已保存规格涉及的剧情持久状态，并通过不可变 `Snapshot` 与全量验证后的 `restore()` 支持原子替换。

因此，本轮没有“已实现但需要修正规格偏差”的目标组件（B 类）；主要工作是需要新增的组件（C 类）。实现前需要优先解决架构文档旧口径、会话生命周期、Action 定义语义和事件诊断消费方式等问题（D 类）。

本次是只读静态代码审查。完整阅读了技术规格、现有规则源码、主要应用入口、相关测试和归档规范；没有运行测试、完整构建或格式化工具有关的命令，也没有依据文件名推断功能存在。

## 2. 当前项目代码结构概况

### 2.1 生产代码

当前 `core` 模块实际包含以下游戏代码：

| 区域 | 现有类型 | 事实 |
|---|---|---|
| 应用入口 | `game.MainGame` | 当前只在 `create()` 加载配置并创建 `PlaceholderScreen`，尚未创建共享规则服务或会话对象：`core/src/main/java/game/MainGame.java:29` |
| 配置 | `game.config.GameInfo`、`StartupOptions` | 配置解析与启动参数，不涉及行动或事件 |
| 规则 | `game.rules.CheckService`、`TimeManager`、`StoryState` 及其辅助枚举/结果类型 | 当前唯一已落地的规则层 |
| 界面 | `game.screen.PlaceholderScreen` | LibGDX 占位界面；其中的 `ChangeListener` 是 Scene2D 输入监听器，不是项目事件系统：`core/src/main/java/game/screen/PlaceholderScreen.java:129` |
| 桌面平台 | `lwjgl3` 中的 `Lwjgl3Launcher` | 负责桌面启动，不含行动或事件逻辑 |

现有 `game.rules` 类型包括：

- 检定：`Ability`、`DiceRoller`、`RandomDiceRoller`、`CheckService`、`CheckResult`
- 时间：`TimeManager`、`TimeSpendResult`
- 状态：`StoryState`、`StoryFlag`、`PreparedFlag`、`ClueStatus`、`ConflictResolution`
- 线索获取结果：`ClueAcquisitionResult`

### 2.2 目标组件搜索

对 `core/src/main/java`、`core/src/test/java`、`lwjgl3/src/main/java` 搜索以下名称及其调用模式，没有找到自定义实现或测试：

```text
ActionCoordinator
ActionRequest
ActionDefinition
ActionRegistry
ActionPreview
ActionEffect
ActionResult
ActionCompletedEvent
GameEvent
EventListener
EventPublisher
PublishContext
WeakReference
ReferenceQueue
ListenerFailure
EventRejection
EventNotificationProgress
GameSession
```

`ChangeListener` 的唯一代码命中位于 `PlaceholderScreen.createExitButton()`，属于 LibGDX UI 输入处理，不能视为 `GameEvent`/`EventListener` 的替代实现。

### 2.3 现有测试

当前与规则层有关的测试类是：

- `core/src/test/java/game/rules/CheckServiceTest.java`
- `core/src/test/java/game/rules/TimeManagerTest.java`
- `core/src/test/java/game/rules/StoryStateTest.java`

除此之外只有配置层测试。项目没有 Action、Event 或 GameSession 测试目录、测试类或测试名称。

## 3. 现有规则系统审查

### 3.1 `CheckService`

实际检查 `core/src/main/java/game/rules/CheckService.java`：

- `roll()` 先完成属性、属性值、DC 和目标值范围验证，再调用注入的 `DiceRoller.rollD20()`（`CheckService.java:45`）。
- `resolve()` 使用已知骰点进行纯计算，不触发随机源（`CheckService.java:59`）。
- `DiceRoller` 可通过构造器注入，默认实现由 `RandomDiceRoller` 提供（`CheckService.java:24-33`）。
- `CheckResult` 不可变，包含骰点、属性修正、额外加值、DC、总值和成功状态（`core/src/main/java/game/rules/CheckResult.java:9`）。

这些行为符合技术规格对 `CheckResolver` 复用 `CheckService` 的集成要求。后续协调器可以在前置条件和时间检查通过后调用 `roll()`，无需复制 D20 规则。

### 3.2 `TimeManager`

实际检查 `core/src/main/java/game/rules/TimeManager.java`：

- 没有长期 `remainingTime` 字段；`evaluate(int currentTime, int cost)` 只根据输入计算结果（`TimeManager.java:44`）。
- 时间范围为 0–12，负成本和非法的当前时间抛出 `IllegalArgumentException`：
  - 时间范围：`TimeManager.java:22-23`
  - 输入验证：`TimeManager.java:45-49`
- 余额不足时返回失败并保持输入时间；零成本在 0 时仍成功；只在正数到 0 的成功转换中设置归零转换标记。
- 它不读取或修改 `StoryState`、风险、装置或剧情 Flag，也不负责行动防重。

这与技术规格“`ActionCostResolver` 负责动态成本、`TimeManager` 负责扣除语义、最终扣时由原子应用器提交”的职责划分一致。

### 3.3 `StoryState`

实际检查 `core/src/main/java/game/rules/StoryState.java`：

- 保存剩余时间、风险、敌人警戒、NPC 信任、永久装置完整度、冲突结果、剧情 Flag、准备标记和四态线索状态（`StoryState.java:20-38`）。
- 每个数值 setter 使用范围校验；无效写入不会改变当前字段（`StoryState.java:57-117`）。
- `snapshot()` 将全部状态写入不可变 `Snapshot`（`StoryState.java:255-265`）。
- `Snapshot` 构造时防御性复制集合，外部集合后续修改不会影响快照（`StoryState.java:407-435`）。
- `restore()` 先完成全部数值、枚举、Flag 和线索状态验证，再统一替换字段；因此正常验证失败不会产生部分更新（`StoryState.java:274-306`）。
- `restore()` 更新原 `StoryState` 实例内部字段，不替换对象引用，满足规格要求其他模块持有的 `StoryState` 引用保持有效。

现有 API 可以直接支撑第一阶段的最小 `ActionEffectApplier` 流程：

```text
staged = StoryState.newGame()
staged.restore(currentState.snapshot())
在 staged 上应用时间与行动效果
验证成功后 currentState.restore(staged.snapshot())
```

任何中途失败只污染临时对象，原状态不变。不过，这是使用现有 API 实现原子性的方式，不代表规格要求的 `ActionEffectApplier` 已经存在。

## 4. ActionCoordinator 差异分析

### 4.1 已具备的集成基础

| 规格需求 | 现有实现 | 结论 |
|---|---|---|
| 复用 D20 检定 | `CheckService.roll()`、`resolve()`、可注入 `DiceRoller` | A：可直接复用 |
| 按当前状态计算扣除 | `TimeManager.evaluate()` 无状态、无副作用 | A：可直接复用 |
| 原子替换完整剧情状态 | `StoryState.snapshot()`、`StoryState.restore()` | A：可作为应用器提交原语 |
| 对象引用稳定 | `StoryState.restore()` 直接替换原对象内部字段 | A：符合规格 |
| 不恢复旧线索双状态 | `ClueManager` 已删除，`StoryState` 单独管理线索状态 | A：符合规格第 5.7 项 |

### 4.2 尚未实现

当前没有规格中的任何 Action 层类型或协调逻辑：

- `ActionRequest`：无不可变请求类型，无 `requestId`/`actionId` 验证。
- `ActionDefinition`：无行动定义及不可变配置。
- `ActionRegistry`：无映射、封闭注册、重复 ID 检查或未知行动处理。
- `ActionPrecondition`、`PreconditionEvaluator`：无 AND 语义、原因收集或只读评估。
- `ActionCostResolver`：无行动定义到实际成本的解析。
- `CheckResolver`：无检定配置到 `CheckService` 参数的解析。
- `ActionEffect`、`ActionEffectResolver`：无成功/失败效果模型或解析。
- `ActionEffectApplier`：无时间和效果的临时应用、验证及原子提交实现。
- `ActionPreview`：无无副作用预览。
- `ActionResult` 及流程状态：无 `EXECUTED`、`UNKNOWN_ACTION`、`PRECONDITION_NOT_MET`、`INSUFFICIENT_TIME` 等结果表达。
- `ActionCoordinator.execute()`：无顺序执行链路。
- `ActionCoordinator.execute()` 的 requestId 缓存：没有可按会话保存首次正常结果的缓存，也没有重入保护或缓存清理入口。
- `ActionCoordinator.preview()`：没有对应实现。

因此，规格第 7.1 节列出的 ActionCoordinator 测试全部缺失，包括未知行动、不满足前置条件、多条原因、时间不足、骰点调用次数、原子失败、预览、重复 requestId、缓存先于发布、监听器异常和 `Error` 重入等测试。

## 5. EventPublisher 差异分析

### 5.1 已有事件相关代码的事实

项目没有自定义事件基础设施：

- 没有 `GameEvent` 父接口。
- 没有泛型 `EventListener<T extends GameEvent>`。
- 没有 `ActionCompletedEvent`。
- 没有监听器注册表、发布器、发布结果或诊断模型。
- `PlaceholderScreen.createExitButton()` 中的 LibGDX `ChangeListener` 只处理按钮输入，不具备类型订阅、同步广播、嵌套限制或事件身份去重能力。

所以 EventPublisher 没有被部分实现，也没有“实现但行为不同”的 B 类项目。

### 5.2 完全缺失的 EventPublisher 能力

| 能力 | 当前状态 |
|---|---|
| `GameEvent`、`EventListener<T>`、`ActionCompletedEvent` | 不存在 |
| `register`、`unregister`、`hasListener`、`getListenerCount`、`clearListeners` | 不存在 |
| listenerId 唯一性、同对象重复注册拒绝、注册顺序 | 不存在 |
| 发布时监听器快照、回调中修改订阅不影响本次发布 | 不存在 |
| `Exception` 记录后继续、`Error` 向外传播 | 不存在 |
| 嵌套发布、默认 16 层深度限制 | 不存在 |
| 单顶层链 256 次共享回调预算 | 不存在 |
| `PublishContext`、顶层结果汇总 | 不存在 |
| `EventDiagnosticRecord`、`ListenerFailure`、`EventRejection`、`EventNotificationProgress` | 不存在 |
| `EventDiagnosticSnapshot` 与 `getLastInterruptedSnapshot()` | 不存在 |
| `EventPublishResult`、状态分类与防御性不可变集合 | 不存在 |
| 按对象身份而非 `equals()` 的弱引用发布去重 | 不存在 |
| `dispose()`、owner-thread 检查、关闭后生命周期规则 | 不存在 |

规格第 7.2 节列出的 EventPublisher 测试也全部缺失。项目已有 JUnit 5 测试结构，后续可直接在同一 `core` 模块下增加纯 Java 单元测试。

## 6. 现有测试覆盖情况

### 6.1 已覆盖的规则能力

| 测试类 | 测试数量 | 与本次规格有关的主要覆盖 |
|---|---:|---|
| `CheckServiceTest` | 23 | D20 边界、数学取整、等于 DC、负数/正数加值、非法输入、非法参数不消耗骰点、合法检定只掷一次、随机范围 |
| `TimeManagerTest` | 13 | 正常扣除、余额不足、零成本、正数到 0、已为 0 不重复报告、负成本、越界时间、调用间无残留状态 |
| `StoryStateTest` | 28 | 初始值、合法范围、非法写入不变、Flag/准备项、四态线索、防御性集合、快照往返、全量验证和原子恢复、永久完整度与战斗局部字段隔离 |

这些测试证明原子替换、时间计算和检定基础已经具备可测试性，但没有验证它们在 `ActionEffectApplier` 或 `ActionCoordinator` 中的组合使用。例如，现有测试没有通过“临时状态应用多个效果，其中一个失败”验证真实行动事务。

### 6.2 与规格测试清单的差距

以下测试组完全不存在：

- 技术规格 7.1 的 `ActionCoordinator` 测试。
- 技术规格 7.2 的 `EventPublisher` 测试。
- `ActionCompletedEvent` 在提交并缓存后发布的时序测试。
- 监听器回调重入同一 `ActionCoordinator`、相同 requestId 返回缓存结果的测试。
- 事件发布抛出 `Error` 后同一 requestId 不重复执行的集成测试。
- owner-thread、dispose 期间快照继续通知、弱引用清理后身份语义仍正确的测试。

本轮只审查测试源码与实际类，没有执行 `gradlew :core:test` 或 `gradlew build`，因此不在本报告中声明当前测试运行结果。

## 7. A/B/C/D 四类差异清单

### A：已经实现且符合规格

| 编号 | 证据 | 结论 |
|---|---|---|
| A-01 | `CheckService.roll()`、`resolve()`、`DiceRoller`；`CheckServiceTest` | 可直接作为 `CheckResolver` 的底层检定服务，不需要重写 D20 逻辑 |
| A-02 | `TimeManager.evaluate()`；`TimeManagerTest` | 已无状态，可作为 `ActionEffectApplier` 前的时间评估器 |
| A-03 | `StoryState.snapshot()`、`StoryState.restore()`；`StoryStateTest.snapshotAndRestoreRoundTripsAllFields()`、`invalidNumericSnapshotDoesNotPartiallyUpdate()` | 已具备全量验证后的原子内部替换和稳定对象引用 |
| A-04 | `StoryState.getClueStatuses()`、`getClueStates()`；`returnedCollectionsCannotModifyInternalState()`、`multiClueSnapshotsUseDefensiveCopiesBothWays()` | 可安全作为行动效果结果的只读状态来源，且返回集合不能反向修改状态 |
| A-05 | `StoryState` 仅保存永久 `sealIntegrity`；`sealIntegrityHasNoBattleLocalField()` | 与规格要求保持战斗临时状态隔离一致 |
| A-06 | 源码和测试中没有 `ClueManager` | 符合规格“不恢复已退役 ClueManager”的约束 |

### B：已经实现但与规格存在差异

未发现 B 类代码。现有 `CheckService`、`TimeManager` 和 `StoryState` 的已实现职责均与技术规格一致；ActionCoordinator 与 EventPublisher 没有任何可判定为“已实现但偏差”的代码。

### C：尚未实现

以下均为 C 类，需要新增实现：

| 类别 | 需要新增的类、接口或功能 | 依据 |
|---|---|---|
| Action 请求与定义 | `ActionRequest`、`ActionDefinition`、不可变校验、`ActionRegistry` | 当前 `game.rules` 无对应类型或搜索命中 |
| 条件与解析 | `ActionPrecondition`、`PreconditionEvaluator`、`ActionCostResolver`、`CheckResolver`、`ActionEffect`、`ActionEffectResolver` | 当前只有底层检定、时间和状态服务 |
| 原子应用 | `ActionEffectApplier` 及临时状态提交流程 | `StoryState` 有原语，但无应用器类 |
| 结果与预览 | `ActionPreview`、`ActionResult`、流程状态 | 当前无对应类型 |
| 协调执行 | `ActionCoordinator.execute()`、`preview()`、同会话 `requestId` 缓存 | 当前无 `ActionCoordinator` |
| 事件基础类型 | `GameEvent`、`EventListener<T>`、`ActionCompletedEvent` | 当前仅存在 LibGDX `ChangeListener` |
| 监听器管理 | `EventPublisher` 注册、注销、查询、清空和快照广播 | 当前无自定义事件系统 |
| 嵌套与预算 | 活动 `PublishContext`、嵌套深度、回调预算 | 当前无发布上下文 |
| 诊断与结果 | `EventPublishResult`、四类诊断记录、拒绝原因、异常中断快照 | 当前无发布结果或诊断模型 |
| 身份去重 | 弱引用身份集合、引用队列清理 | 当前无 `WeakReference`/`ReferenceQueue` 实现 |
| 生命周期 | owner thread、dispose 状态、关闭后 API 规则 | 当前无 `EventPublisher` 生命周期 |
| 测试 | 技术规格第 7 节全部 Action/Event 测试 | 当前测试目录只有配置与三个基础规则测试类 |

### D：存在设计冲突或风险

#### D-01：旧架构文档与技术规格的权威口径不一致

`ARCHITECTURE.md:310-323` 仍规定 `TimeManager` 读取状态、执行扣除、通知隐藏事件并防止重复应用；`ARCHITECTURE.md:325-335` 仍把线索状态交给 `ClueManager`。但技术规格第 5 节明确要求：

- `TimeManager` 不读取剧情 Flag；
- 行动去重由 `ActionCoordinator.requestId` 承担；
- 不恢复已退役的 `ClueManager`；
- 线索由 `StoryState` 管理。

当前 Java 代码与最新技术规格一致，与旧架构段落不一致。这不是本轮代码缺陷，但会影响后续实现者选择依赖边界。需要项目负责人确认“技术规格及当前代码覆盖旧架构段落”，之后再安排文档同步；本轮没有修改现有 Markdown。

#### D-02：`StoryState` 的公开 mutator 尚未从 API 上强制统一状态入口

技术规格要求普通玩家行动通过 `ActionEffectApplier` 提交，`DEVELOPMENT_RULES.md:318-337` 也要求 UI 不直接修改状态。当前 `StoryState.setTimeRemaining()`、各级 setter、`setFlag()`、`acquireClue()` 和线索状态方法均为公开方法（`StoryState.java:57-252`）。现有生产代码没有调用它们，因此当前没有已经发生的越权写入，但未来 UI 或流程代码可以直接进行多个非原子调用。

建议先由 `ActionEffectApplier` 使用临时快照保证事务，并禁止 UI 持有可变 `StoryState`。若要形成编译期约束，需要另行决定是否收窄这些方法的可见性，或增加专用事务/应用器 API；该修改会影响现有测试和存取档恢复入口，不宜在首次实现 Action 层时顺手改动。

#### D-03：`requestId` 的“当前会话”缺少生命周期承载对象

技术规格第 2.5 节要求缓存生命期为当前会话，退出或重新载入会话后清空。现有项目没有 `GameSession`，`MainGame.create()` 也没有创建会话级服务。需要确认：

- `ActionCoordinator` 是否按会话创建、每次新游戏/读档整体替换实例，由其自然清空缓存；
- 还是由较长期存在的协调器提供显式会话重置入口。

若此边界不明确，缓存可能跨新游戏/读档残留，或在普通 Screen 重建时被错误清空。

#### D-04：行动内容模型不足以直接实现 `ActionDefinition` 与效果解析

技术规格列出了 `ActionDefinition` 的高层字段，但没有给出实际行动配置结构，包括：

- 前置条件的可执行表达形式；
- 成功/失败效果的类型和参数；
- 线索“首次获得但已经存在”如何处理；
- 数值夹限和非法效果如何回滚；
- 隐藏条件/隐藏 DC 与公开预览字段如何标记。

这些属于内容模型设计。实现前需要由一个最小 Action 样例锁定配置结构，不能由协调器硬编码章节行动或根据剧情文本猜测效果。

#### D-05：检定失败时是否仍提交基础时间成本，规格没有独立明文规则

技术规格流程将检定放在时间/效果原子提交之前，并定义 `EXECUTED` 不表示 D20 成功；这强烈暗示检定失败的行动仍完成执行并提交解析出的时间成本与失败效果。但第 2.3 节“时间成本由独立参数传入”与第 2.6 节 `EXECUTED` 没有单独声明“检定失败时支付规则”。

实现前应确认：检定实际掷出且行动进入效果解析后，无论检定为成功或失败都提交 `ActionCostResolver` 解析出的同一基础成本，除非具体行动定义另有规则。此项不能由实现者根据“失败”二字自行决定。

#### D-06：非 `Error` 的发布诊断由谁消费尚未定义

规格要求 `ActionResult` 不包含 `EventPublishResult`，但 `ActionCoordinator.execute()` 返回的是 `ActionResult`。发布器返回的普通监听器失败、拒绝和进度诊断若被协调器直接丢弃，应用层将无法获知；规格只定义了 `Error` 的最近中断快照，没有定义正常返回时诊断的查询或日志去向。

需要确认采用以下哪一种最小方案：

1. `ActionCoordinator` 将 `EventPublishResult` 诊断写入统一日志，返回类型不变；
2. 应用层也持有 `EventPublisher` 并自行订阅/查询最近结果（需要增加查询合同）；
3. 为协调器增加独立诊断 sink，但不要把 `EventPublishResult` 放进不可变 `ActionResult`。

#### D-07：ActionCoordinator 的线程约束是否采用显式检查尚未决定

技术规格第 2.8 节与第 9.6 项允许实现阶段决定是否增加 ActionCoordinator owner-thread 检查；EventPublisher 则明确要求所有公开操作检查 owner thread。若只给 EventPublisher 做线程检查，行动状态仍可能在错误线程被部分修改后才在发布阶段失败。建议至少让 ActionCoordinator 与 EventPublisher 使用同一主线程约束，并明确是否抛出 `IllegalStateException`；这是一项实现前确认，不应自行扩写规格。

## 8. 建议的分阶段实现顺序

在解决或明确 D-01、D-03 至 D-07 后，建议按以下小阶段实施，每阶段单独测试：

1. **事件基础与订阅管理**：`GameEvent`、`EventListener<T>`、`ActionCompletedEvent`（待 `ActionResult` 可用）、监听器注册/注销/快照广播。
2. **发布结果与基础诊断**：`EventPublishResult`、诊断记录、稳定 sequenceNumber、同步异常继续通知。
3. **嵌套与预算**：共享 `PublishContext`、深度 16、回调 256、多个未完成事件的拒绝与进度记录。
4. **身份去重与生命周期**：弱引用身份集合、引用队列清理、单次发布、owner thread、dispose 和 `Error` 中断快照。
5. **Action 基础模型**：先以一个真实但不扩写剧情规则的最小行动样例确定 `ActionDefinition`、前置条件与效果数据模型；实现 `ActionRequest`、`ActionRegistry`、`ActionResult` 与 `ActionPreview`。
6. **只读解析器**：`PreconditionEvaluator`、`ActionCostResolver`、`CheckResolver`、`ActionEffectResolver`，全部保持无副作用。
7. **原子应用器**：使用 `StoryState` 快照副本应用时间和效果，验证后调用原对象 `restore()`；提供失败后原状态不变的测试。
8. **ActionCoordinator**：实现 `preview()`、`execute()`、先缓存后发布的 requestId 幂等、重入保护和会话级清理。
9. **集成回归**：加入技术规格第 7 节测试，验证事件发布期间 `Exception` 不回滚、`Error` 传播但 requestId 不重放。

`EventPublisher` 的基础类型不依赖具体章节内容，可以先行。`ActionCompletedEvent` 依赖最小 `ActionResult`，应在 Action 结果模型稳定后接入，避免提前建立占位字段。

## 9. 需要项目负责人确认的设计问题

1. 确认技术规格与当前 `StoryState`/无状态 `TimeManager` 的架构取代 `ARCHITECTURE.md` 中旧的 `TimeManager`/`ClueManager` 描述；何时同步正式架构文档。
2. 确认 `requestId` 缓存的会话生命周期由会话对象整体替换，还是由长期 `ActionCoordinator` 提供显式重置方法。
3. 确认最小行动配置/效果模型，以及哪些效果属于原型首批实现；在确认前不要把章节行动硬编码进协调器。
4. 确认检定失败后基础时间成本仍按已解析成本提交的具体规则。
5. 确认普通 `EventPublishResult` 失败的日志或诊断 sink 合同。
6. 确认 `ActionCoordinator` 是否也强制检查 owner thread；建议与 `EventPublisher` 保持一致。
7. 确认后续包结构：继续扁平放在 `game.rules`，或经批准后新增 action/event 子包。本报告不擅自决定包迁移。

## 10. 可能影响现有代码的修改范围

### 10.1 后续预计新增

- `core/src/main/java/game/rules` 或其获准子包下的 Action 与 Event 实现。
- `core/src/test/java/game/rules` 或其获准子包下的 Action 与 Event 测试。
- 可能新增独立诊断/拒绝原因的枚举或不可变结果类型。

### 10.2 预计只需复用的现有代码

- `CheckService`、`CheckResult`、`DiceRoller`：无需修改检定公式。
- `TimeManager`、`TimeSpendResult`：无需恢复内部时间状态。
- `StoryState`、`StoryState.Snapshot`：首版 `ActionEffectApplier` 可基于现有 API 实现，无需先修改其字段结构。
- `StoryFlag`、`PreparedFlag`、`ClueStatus`：只按已有定义应用效果，不另建重复状态。

### 10.3 后续可能需要调整，但本轮不得改动

- `StoryState` 的 mutator 可见性或事务入口，用于从编译期收窄状态修改范围。
- `MainGame` 与未来的 `GameSession` 生命周期，用于创建/释放 `EventPublisher` 和会话级 `ActionCoordinator`。
- `ARCHITECTURE.md` 中旧的 `TimeManager`/`ClueManager` 职责描述。
- 应用层诊断日志接入，用于消费 `EventPublishResult`。

当前任务禁止修改 Java、测试、Gradle 和现有 Markdown；上述项目仅是后续实施影响分析，没有在本轮执行。

## 11. 审查依据完整性

- 已完整阅读 `docs/technical/ActionCoordinator_EventPublisher_Technical_Spec.md`。
- 已阅读全部现有 `game.rules` 生产类型及其测试。
- 已阅读 `MainGame`、桌面启动边界和占位界面，确认没有隐藏的会话或事件服务。
- 已在全部生产与测试 Java 源码中搜索目标类、接口及弱引用机制，没有发现遗漏实现。
- 已对照 `DEVELOPMENT_RULES.md` 和 `ARCHITECTURE.md` 的依赖、统一入口、时间和事件约束。
- 未执行测试或构建；本报告不对运行时测试结果作任何声明。
