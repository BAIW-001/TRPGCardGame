# 行动执行与事件发布系统技术规格

> 项目：`TRPGCardGame`
> 文档状态：实现基线（供后续分阶段 Java 实现使用）
> 规格版本：1.1（整合架构决策补充规格与 Implementation Blockers Resolution v1.1）
> 更新日期：2026-12-19
> 权威关系：本文是编码的主要依据；`ActionCoordinator_EventPublisher_Architecture_Decisions_Addendum.md` 保留决策沿革，`ActionCoordinator_EventPublisher_Implementation_Blockers_Resolution_v1.1.md` 保留阻塞项专项决策，`IMPLEMENTATION_GAP_REVIEW.md` 是历史代码快照。若历史文件与本文不一致，以本文整合后的规则为准；涉及剧情事实时继续以 `STORY_DESIGN.md` 为唯一来源。
> 重要说明：本文不代表目标类型已经存在。编码前仍须保护工作区、核对源码 API，并遵守本规格末尾的未决阻塞项。

---

## 1. 目标与设计原则

本模块负责执行一次玩家行动，并在行动状态成功提交后发布行动完成事件。

核心原则：

1. **单次行动边界清晰**：`ActionCoordinator` 只负责一次行动，不负责章节流程、节点切换、战斗启动或结局判定。最终结局选择由独立 `FinalDecisionService` 负责。
2. **属性值与会话归属清晰**：不可变 `AbilityValues` 由 `GameSession` 持有；不将其加入 `StoryState`，也不允许通用 `ActionEffect` 修改基础属性。
3. **先验证、后掷骰、再提交**：请求、定义、前置条件、动态时间成本、时间可用性和所有可能效果分支必须先完成只读验证。只有预验证通过后才可掷骰。
4. **预览无副作用**：`preview()` 不掷骰、不扣时间、不修改状态、不发布事件。
5. **请求幂等**：同一会话中，相同 `requestId` 只代表一次逻辑请求；缓存命中不产生新的副作用。
6. **严格提交顺序**：临时状态应用并验证通过 → 原子提交 → 创建 `ActionResult` → 缓存结果 → 发布事件 → 诊断交接 → 返回结果。
7. **时间归零只交接、不擅自处理剧情**：协调器通过 `ActionResult` 返回归零信号，章节流程控制器负责 `EVT_TIME_ZERO_01` 和 `time_zero_processed`。
8. **事件不可变、同步发布**：事件对象不可变；监听器按注册顺序同步执行；同一事件对象按身份最多发布一次。
9. **诊断完整且不污染行动结果**：监听器异常、发布拒绝、通知未完成由 `EventPublishResult` 表达；诊断 sink 自身异常不影响已提交行动。
10. **单线程与禁止重入**：行动执行和事件发布限定在 owner thread；一个协调器执行或发布当前行动时，禁止重入 `execute()` 或 `preview()`。

---

## 2. ActionCoordinator

### 2.1 职责边界

`ActionCoordinator` 是行动执行器（Action Executor），负责协调一次 `ActionRequest` 的完整执行过程。

负责：

- 在 owner thread 上执行会话有效性、关闭状态和禁止重入检查。
- 根据规范化后的 `requestId` 查找当前会话缓存。
- 根据 `actionId` 查找行动定义。
- 评估全部行动前置条件。
- 根据定义和当前 `StoryState` 解析动态时间成本。
- 通过无状态 `TimeManager` 检查并计算一次时间支付。
- 解析所有可能的效果分支，并在独立临时状态上预验证。
- 预验证通过后，根据需要执行一次 D20 检定。
- 选择实际成功、失败或无检定分支并原子提交时间与状态变化。
- 创建包含时间归零信号的不可变 `ActionResult`，先缓存，再发布 `ActionCompletedEvent`。
- 将正常返回的 `EventPublishResult` 交给 `EventDiagnosticSink`。
- 提供无副作用的行动预览。

不负责：

- 章节流程推进、节点切换、战斗启动、战斗结束或结局判定。
- 处理时间归零剧情；只返回归零信号。
- 写入或清除 `conflictResolution`；该状态由 `FinalDecisionService` 的受保护入口管理。
- UI 展示、隐藏信息的公开过滤之外的权限系统或具体剧情脚本。
- 在监听器回调中自动执行下一行动。

章节流程控制器应在 `execute()` 返回后读取 `ActionResult` 和已提交 `StoryState`，处理时间归零、推进节点或启动后续流程。

### 2.2 类结构与依赖

```text
GameSession
 ├─ StoryState
 ├─ AbilityValues
 ├─ ActionCoordinator
 │   ├─ ActionRegistry
 │   ├─ PreconditionEvaluator
 │   ├─ ActionCostResolver ──> StoryState
 │   ├─ CheckResolver
 │   │   ├─ AbilityValues
 │   │   └─ CheckService
 │   ├─ ActionEffectResolver
 │   ├─ ActionEffectApplier
 │   │   ├─ TimeManager
 │   │   └─ StoryState
 │   ├─ EventPublisher
 │   └─ EventDiagnosticSink
 └─ EventPublisher
```

`GameSession` 是 `StoryState`、`AbilityValues`、协调器和发布器的生命周期边界。目标实现可调整内部持有方式，但不得在协调器内创建第二份 `StoryState` 或 `AbilityValues`，也不得跨会话注入依赖。`FinalDecisionService` 作为独立领域入口使用同一会话的 `StoryState` 与剧情条件，不并入通用效果链。

### 2.3 核心数据类型

#### ActionRequest

- 不可变，至少包含 `requestId` 与 `actionId`。
- 两个字段都必须为非 null、trim 后非空；对象保存归一化后的值。
- `requestId` 标识逻辑请求，不表示按钮点击或允许重试的同一操作。

#### AbilityValues

- 独立、不可变的值对象，由 `GameSession` 持有，不加入 `StoryState`。
- 使用当前真实枚举 `Ability.PERCEPTION`、`PERSUASION`、`KNOWLEDGE`、`MECHANICS`。
- 必须同时提供四项属性值，并提供按 `Ability` 只读查询的方法。
- 新游戏原型值来自 `GAME_DESIGN.md` 3.1：察觉 14、交涉 12、学识 12、机械 10；这些仍是待平衡测试的原型参数。
- 存档负责保存并恢复四项属性；普通 `ActionEffect` 禁止修改。
- **当前文档阻塞项：** `GAME_DESIGN.md` 尚未定义统一数值合法上限；现有 `CheckService` 的输入契约只要求属性值 `>= 1`。实现 `AbilityValues` 的完整范围验证前，项目负责人必须补齐或确认正式合法范围。本文不自行发明上限。

#### ActionDefinition

不可变的行动规则定义，包含：

- `actionId`。
- `baseTimeCost`。
- 不可变 `costModifiers` 列表。
- 不可变 `preconditions` 列表。
- 可选 `checkDefinition`。
- 不可变 `successEffects`、`failureEffects`、`noCheckEffects`。
- `isCheckInfoPublic`、`isPreconditionFailureReasonPublic` 隐藏策略。

#### CostModifier

- 一条 `ActionPrecondition` 与一个 `int delta`，`delta` 可正、负或零。
- 规则列表不可变并保持定义顺序。
- 命中规则累加，不存在优先级覆盖或只取第一条。

#### CheckDefinition

- `ability`：真实 `Ability` 枚举。
- `difficultyClass`：整数且 `>= 1`。
- `bonus`：整数，可为负、零或正。
- 不包含属性值和骰点结果；属性值在运行时由同一会话的 `AbilityValues` 提供。

#### ActionPrecondition

只接受明确、可验证的数据类型，不接受任意 Lambda、脚本字符串或反射表达式。首版条件族包括：

- `StoryFlag` 是否等于指定布尔值。
- `PreparedFlag` 是否已存在或不存在。
- 指定线索状态集合是否包含指定 `ClueStatus`。
- `riskLevel`、`enemyAlert`、`npcTrustMare`、`sealIntegrity`、`timeRemaining` 的数值比较。

所有行动前置条件采用 AND；成本修正中的条件独立评估，不满足时只表示对应修正不生效，不阻止行动。

首版每条前置条件可提供更严格的 `isFailureReasonPublic`；实际是否公开具体原因由行动级 `isPreconditionFailureReasonPublic` 与条件级标记共同决定，任一要求隐藏时不得向 UI 泄露。成本条件是否命中仍会反映在允许公开的预计总成本中，但不得额外泄露内部判断值或异常文本。

#### ActionRegistry

- 构造时接收完整行动定义集合，验证非 null 和归一化 `actionId` 唯一。
- 构造完成后内部映射不可修改，不提供运行时注册、注销或覆盖。
- 重复 ID、null 定义或其他构造错误抛出配置异常，不生成只初始化一半的注册表。
- 未知 `actionId` 产生 `UNKNOWN_ACTION`，不掷骰、不扣时、不修改状态。

#### ActionEffect

首版允许的通用效果仅为：

- `SetStoryFlag`：按现有 `StoryState.setFlag(flag, boolean)` 设置或清除。
- `MarkPreparedFlag`：只添加准备标记，重复调用幂等；不提供清除分支。
- `AcquireClue`：获取线索；已存在时不得重置其他状态。
- `AddClueStatus`：添加 `FOUND`、`UNDERSTOOD`、`VERIFIED` 或 `USED` 中的指定状态；不删除其他状态，重复添加幂等。
- 风险、敌人警觉、NPC 信任、永久封印完整度的严格整数增减。

禁止：

- 修改 `conflictResolution`。
- 修改角色基础属性。
- 在 `ActionEffect` 中重复包含时间成本。
- 自动由线索状态推导 `StoryFlag`。
- 自动夹限（clamp）或超出既有状态范围。

#### ActionEffectApplier

- 使用原状态的 `Snapshot` 恢复一个临时 `StoryState`。
- 分别从同一个初始快照预验证成功与失败两个分支，分支之间不得共享临时中间状态。
- 预验证和最终应用都按效果列表顺序执行，后者以前者结果为基准。
- 通过 `TimeManager` 的时间语义在临时状态中提交成本。
- 全部成功后，使用原 `StoryState.restore(staged.snapshot())` 替换内部数据，保持对象引用稳定。
- 任一步失败不调用原对象 `restore()`，原状态保持不变。

#### ActionResult、ActionPreview

- `ActionResult` 与 `ActionPreview` 均不可变。
- `ActionResult` 保留流程状态、请求与行动标识、条件结果、公开未满足原因、是否检定、可选 `CheckResult`、实际成本、执行后剩余时间、`timeZeroTriggered` 和状态变化摘要。
- `ActionPreview` 只包含经过隐藏策略过滤的公开信息，不包含骰点、未来结果或隐藏条件内部值。

#### FinalDecisionService

独立于通用 `ActionEffect` 的最终选择入口。它只允许从 `UNDECIDED` 首次写入一个最终结局，写入后锁定；`RECONSTRUCTION` 必须按 `STORY_DESIGN.md` 8.4 重新验证全部五项正式条件。

### 2.4 ActionDefinition 构造不变量

有检定行动：

- `checkDefinition != null`。
- `noCheckEffects` 必须为空。
- `successEffects`、`failureEffects` 可为空。

无检定行动：

- `checkDefinition == null`。
- `successEffects`、`failureEffects` 必须为空。
- 使用 `noCheckEffects`，该列表可为空。

通用约束：

- `actionId` 非 null 且 trim 后非空；注册表按归一化 ID 检查唯一性。
- `baseTimeCost >= 0`。
- `costModifiers`、`preconditions` 和三个效果列表均防御性复制，不能为 null。
- 列表元素不能为 null；列表顺序具有规则意义。
- 空效果列表合法，表示该分支只支付时间。
- `difficultyClass >= 1`；`Ability` 不得为 null。
- 违反上述构造约束统一抛出明确的配置参数异常，不等到执行时才接收畸形定义。

### 2.5 动态时间成本

解析顺序：

1. 从 `baseTimeCost` 开始。
2. 按定义顺序评估全部 `costModifiers`。
3. 每个满足条件的 `delta` 使用溢出安全的整数运算累加。
4. 所有命中项均生效，不采用“首个匹配覆盖”。
5. 最终成本 `< 0` 或中间计算溢出时，在掷骰和其他副作用前作为规则配置错误拒绝。
6. 最终成本 `0` 合法；`1` 起的成本由 `TimeManager.evaluate(currentTime, cost)` 检查是否可支付。

成本解析只读。`preview()` 与 `execute()` 调用同一解析逻辑；`execute()` 必须基于最新状态重新计算，不能复用旧预览。禁止按 `actionId` 编写特殊成本分支；例如 S09 绕行的警觉修正必须由 `costModifiers` 数据表达。

### 2.6 线索与效果语义

- `ClueStatus` 不是等级或全序。
- `FOUND` 是 `UNDERSTOOD`、`VERIFIED`、`USED` 的必要前置条件；后三种状态彼此独立。
- 前置条件 `HasClueStatus` 使用状态集合的 `contains` 语义，不使用 `ordinal`、`>=` 或等级比较。
- `AddClueStatus` 只添加成员，不替换、不删除其他成员；重复添加为幂等操作。
- 首次获取线索建立 `FOUND`；重复获取不重置或降低已有状态。
- 添加除 `FOUND` 外的状态前，该线索必须已存在 `FOUND`。
- 不自动设置 `pressure_system_understood`、`bypass_confirmed`、`counterweight_prepared` 等 Flag。
- 实现复用当前 `StoryState.acquireClue()`、`hasClueStatus()`、`markClueUnderstood()`、`markClueVerified()`、`markClueUsed()` 和 `markPrepared()` 的现有语义，不恢复 `ClueManager`。

### 2.7 效果预验证与掷骰顺序

`execute()` 的规则验证顺序固定为：

1. owner-thread、会话 active/closed 与 `executing` 重入检查。
2. `requestId` 缓存检查；未命中才进入新请求执行。
3. 校验请求并查找 `ActionDefinition`。
4. 评估全部前置条件；任一不满足返回 `PRECONDITION_NOT_MET`。
5. 解析全部动态成本；非法结果按配置错误拒绝。
6. 使用 `TimeManager.evaluate()` 检查时间；不足返回 `INSUFFICIENT_TIME`。
7. 解析本次可能使用的效果分支：
   - 有检定：成功和失败两个分支。
   - 无检定：`noCheckEffects`。
8. 分别以相同原始 `StoryState.Snapshot` 创建临时状态，在临时状态上模拟支付成本并依次应用该分支全部效果，验证最终状态合法。
9. 任一可能分支存在可预见的约束冲突（例如风险值将超出 0–3）时，在掷骰前抛出状态相关的规则配置错误；不产生 `ActionResult`，不缓存，不扣时，不发布事件，不消耗骰点。
10. 预验证全部通过后，才在需要时调用 `CheckResolver` 与 `CheckService.roll()`。
11. 选择实际分支，在临时状态上应用时间成本和效果，验证后原子提交。
12. 创建 `ActionResult`，先缓存，再发布事件并执行诊断交接。

预验证不修改原状态、不掷骰、不发布事件。定义构造阶段可发现的问题应更早拒绝，不能推迟到执行阶段。

程序缺陷、并发破坏或不可预期异常必须向上传播；不得伪装成玩家检定失败，也不得新增 `EFFECT_REJECTED` 之类的普通行动结果。

异常类型按职责区分：不可变定义、请求、注册表及构造参数的静态非法输入抛出 `IllegalArgumentException`；构造时合法、但当前状态使动态成本或效果分支不合法的预验证失败抛出 `IllegalStateException`。这两种配置/规则错误都不产生并缓存 `ActionResult`，且必须发生在任何掷骰、扣时、发布或其他状态副作用之前。

### 2.8 requestId 幂等语义

`requestId` 表示一次逻辑请求，而不是一次可重复尝试的按钮点击。

- 同一会话中，第一次产生的正常 `ActionResult` 必须缓存。
- 缓存范围包括 `EXECUTED`、`UNKNOWN_ACTION`、`PRECONDITION_NOT_MET`、`INSUFFICIENT_TIME`。
- 相同 `requestId` 再次调用时直接返回首次缓存结果，不重新检查状态、不重新掷骰、不重复扣时间、不重复发布事件、不重复调用诊断 sink。
- 相同 `requestId` 即使携带不同 `actionId`，仍返回第一次结果。
- 若要在状态变化后重新尝试同一行动，必须创建新的 `requestId`。
- 在产生 `ActionResult` 之前抛出的配置、程序或不可预期异常不缓存。
- 行动已提交并缓存后，即使事件发布、诊断处理期间发生 `Error`，缓存仍保留；之后同 `requestId` 返回缓存结果。
- 缓存仅存在于 `ActionCoordinator` 实例和当前 `GameSession`，不写入 `StoryState` 或存档。
- 普通 Screen 重建不清空缓存；新游戏、成功读档或会话替换创建新协调器后自然清空。
- 当前会话不设置缓存数量上限。

执行期间的重复调用属于重入，不由缓存豁免：若 `executing == true`，任何对同一协调器 `execute()` 或 `preview()` 的调用都先抛出 `IllegalStateException`。因此监听器不能通过提交相同或不同 `requestId` 触发新行动。

### 2.9 ActionResult

`ActionResult` 为独立不可变对象，至少表达：

- 流程状态。
- `actionId`、`requestId`。
- 前置条件评估结果及经过公开策略过滤的未满足原因。
- 是否执行检定。
- 可选 `CheckResult`；不得伪造。
- `timeSpent`。
- `timeRemainingAfterAction`。
- `timeZeroTriggered`：仅本次成功支付使时间从正数变为 0 时为 true；不表示剧情已处理。
- 状态变化摘要。

首版流程状态：

- `EXECUTED`
- `UNKNOWN_ACTION`
- `PRECONDITION_NOT_MET`
- `INSUFFICIENT_TIME`

`EXECUTION_ERROR` 可保留为未来显式设计的状态名，但首版不产生它。`CHECK_FAILED` 不是流程状态；检定失败且行动正常完成时为 `EXECUTED`，并通过 `CheckResult.isSuccess()` 表达。

未执行检定的结果中 `checkExecuted == false` 且不含 `CheckResult`；未知行动、前置条件失败和时间不足同样是未执行检定。

`ActionResult` 不包含 `EventPublishResult`。事件发布诊断由 `EventPublisher`、`EventDiagnosticSink` 和故障处理器独立管理。

### 2.10 preview()

`preview(ActionRequest)` 返回不可变 `ActionPreview`，且必须：

- 执行 owner-thread、会话 active/closed 和禁止重入检查。
- 不查询或写入 `requestId` 执行缓存，不占用逻辑请求。
- 不掷骰、不扣时间、不修改 `StoryState`、不发布事件、不调用诊断 sink。
- 重新读取当前状态并重新解析动态成本。
- 显示行动是否存在、可公开的前置条件及失败原因、预计成本、时间是否足够、是否需要检定、可公开的检定信息和是否允许执行。
- 不泄露隐藏条件、隐藏 DC、内部数值、异常详情或未公开剧情信息。

`execute()` 不得把预览当作授权或缓存输入，必须重新执行全部验证。

### 2.11 异常、线程与重入边界

- 所有公开的 `execute()`、`preview()` 和会话状态操作遵守 owner-thread 约束；非 owner thread 在任何读取业务状态、掷骰、扣时或发布前抛出 `IllegalStateException`。
- 已关闭会话中的协调器调用抛出 `IllegalStateException`。
- `executing == true` 时重入 `execute()` 或 `preview()` 抛出 `IllegalStateException`，并在 `finally` 中可靠恢复标志。
- `EventPublisher` 自身仍允许嵌套事件发布；该能力不授权当前 `ActionCoordinator` 在未结束行动中执行下一行动。
- 状态提交必须原子；提交后的普通事件监听器异常不回滚状态。
- 事件发布期间 `Error` 按事件系统规则传播，但已缓存的结果与已提交状态保留。

### 2.12 最终结局选择的独立边界

通用 `ActionEffect` 不允许修改 `conflictResolution`。最终选择由 `FinalDecisionService` 处理：

1. 目标值必须为非 null 的最终值，不接受通过普通选择写成 `UNDECIDED`。
2. 只有当前 `conflictResolution == UNDECIDED` 才允许首次写入。
3. 写入 `BLOCKADE`、`EVACUATION` 或 `RECONSTRUCTION` 后永久锁定，禁止改成其他结局或恢复 `UNDECIDED`。
4. 选择 `RECONSTRUCTION` 时必须在确认事务内重新验证 `STORY_DESIGN.md` 8.4 的五项条件：
   - `pressure_system_understood == true`
   - `bypass_confirmed == true`
   - `counterweight_prepared == true`
   - `control_access_obtained == true`
   - `seal_integrity >= MINIMUM_OPERATIONAL_INTEGRITY`
5. `MINIMUM_OPERATIONAL_INTEGRITY` 的数值只从 `docs/story/DEVICE_STATE_LEDGER.md` 的单一权威定义读取，不复制数值。
6. 条件失败或已选择时拒绝写入，保持原值不变，并返回可解释原因。
7. 救援行动和 A/B 后果分档继续遵循 `STORY_DESIGN.md` S10 与 8.4；不得在这里复制或扩展剧情规则。
8. 读档恢复已锁定选择时不得重新选择、重复扣时或重复结算。

实现 `FinalDecisionService` 前，必须为 `StoryState` 提供受保护的最终选择转换 API，或收窄当前可任意覆盖的公开 setter；不得直接让服务调用无生命周期约束的旧 setter 来宣称已经锁定。该工作属于未来独立实现阶段，本规格不授权修改代码。

---

## 3. 事件系统

### 3.1 基础类型

#### GameEvent

所有游戏事件的统一父接口。

- 事件对象必须不可变。
- 字段通过构造器初始化。
- 集合字段应防御性复制，并对外提供不可修改视图。
- 事件发布 API 只接受具体事件类型，不允许直接以 `GameEvent` 父接口类型发布。

#### EventListener<T extends GameEvent>

泛型监听器接口。每个订阅只绑定一种具体事件类型。

- 不支持父接口类型订阅。
- 同一监听器对象可以分别订阅多个事件类型。
- 同一事件类型下，同一个监听器对象只能注册一次。

#### ActionCompletedEvent

- 实现 `GameEvent`。
- 持有不可变 `ActionResult`。
- 只对 `ActionResult` 流程状态为 `EXECUTED` 的行动，在状态成功提交、结果创建并缓存后发布；`UNKNOWN_ACTION`、`PRECONDITION_NOT_MET`、`INSUFFICIENT_TIME` 不发布。
- 同一个事件对象只允许发布一次。

### 3.2 EventPublisher 职责

`EventPublisher` 提供同步事件发布和监听器管理。

主要操作：

- `register(eventType, listenerId, listener)`
- `unregister(eventType, listener)`
- `hasListener(eventType, listener)`
- `getListenerCount(eventType)`
- `clearListeners(eventType)`
- `publish(event)`
- `getMaxNestingDepth()`
- `getMaxCallbackCount()`
- `isDisposed()`
- `getLastInterruptedSnapshot()`（异常中断诊断快照接口，具体命名可在实现前统一）
- `dispose()`

### 3.3 监听器注册规则

- 允许运行时注册和移除监听器。
- 不设置优先级，按注册顺序通知。
- 每次注册必须提供非空监听器标识 `listenerId`。
- 同一事件类型下，监听器标识必须唯一。
- 同一事件类型下，同一个监听器对象不得重复注册，即使使用不同标识也不允许。
- 不同事件类型可以使用相同监听器标识。
- 重复对象或标识冲突时抛出 `IllegalArgumentException`，原有订阅保持不变。
- 注册成功返回 `void`。
- 取消订阅使用事件类型和监听器对象，不依赖监听器标识；成功返回 `true`，未找到返回 `false`。
- 不提供一次性订阅、暂停/恢复、分组管理或 Predicate 过滤 API。
- 监听器可在回调中取消自身订阅。

### 3.4 发布快照与通知顺序

- `publish()` 同步执行。
- 发布开始时获取该事件类型当前监听器列表的快照。
- 按快照中的注册顺序逐个通知。
- 发布期间新增、移除或清空监听器只影响下一次发布。
- 即使监听器在当前发布期间被移除，当前快照仍会调用它。
- 监听器抛出 `Exception` 时记录失败并继续通知其他监听器。
- 不捕获 `Error`；`Error` 向外传播。
- `RuntimeException` 属于 `Exception`，按普通监听器失败记录。
- 监听器异常不应中断其他监听器的通知。

### 3.5 嵌套发布

允许监听器回调中再次调用 `publish()`：

- 嵌套发布同步立即执行。
- 嵌套事件通知完成后，返回父事件并继续父事件剩余监听器。
- 最大嵌套深度默认 `16`。
- 顶层事件深度为 `1`；第 `17` 层拒绝。
- 超过深度上限时不通知该事件监听器，返回拒绝结果；父事件继续。
- 嵌套拒绝和嵌套监听器失败自动汇总到本次顶层发布结果。
- 递归调用风险由最大嵌套深度限制。

### 3.6 回调总次数限制

- 单次顶层发布链的回调总次数默认上限 `256`。
- 顶层发布及其所有嵌套发布共用同一预算。
- 每次调用监听器之前检查预算；实际回调次数不得超过上限。
- 上限可在构造器配置，必须大于 `0`，构造后不可修改。
- 最大值可设置为 `1`。
- 达到上限时，当前事件尚未执行的监听器不再调用。
- 已执行的回调不回滚。
- 当前事件通知标记为未完成，并产生：
  1. 一条 `EventRejection`，原因 `MAX_CALLBACK_COUNT_EXCEEDED`；
  2. 一条 `EventNotificationProgress`，记录该事件的快照监听器总数、成功数、失败数、未执行数。
- 若预算耗尽导致多个尚未完成的父/子事件依次退出，每个通知未完成的事件都应有自己的拒绝和进度记录。
- 深度超限发生在通知开始前，不生成通知进度记录。
- 顶层发布结果应汇总整条事件链的诊断记录。

### 3.7 事件对象身份去重

- 同一个事件对象实例最多发布一次。
- 按对象身份判断：`==`，不按 `equals()` 或字段内容判断。
- 重复发布返回 `REJECTED`，拒绝原因 `EVENT_ALREADY_PUBLISHED`；不通知监听器、不抛异常。
- 第一次发布的结果不受重复发布影响。
- 去重记录在发布器生命周期内有效；`dispose()` 后清除。
- 应使用弱引用身份去重结构，避免发布器强引用所有历史事件对象。
- 不可直接使用普通 `WeakHashMap`，因为它按 `equals()`/`hashCode()` 语义工作，不满足严格对象身份语义。
- 建议实现方式：弱引用包装对象缓存 `System.identityHashCode()`，通过引用对象身份或非空 referent 的 `==` 比较；结合 `ReferenceQueue` 清理失效记录。
- 事件对象在开始发布时就登记去重记录。即使之后有 `Error` 中断，再次发布同一对象也应拒绝，避免重复副作用。

### 3.8 发布上下文

使用内部 `PublishContext` 管理一次顶层发布链：

- 当前嵌套深度。
- 本次最大嵌套深度。
- 已执行回调次数。
- 失败、拒绝和通知进度记录。
- 全局递增诊断顺序编号。
- 顶层事件类型。

嵌套发布复用同一个上下文，不创建独立顶层上下文。

顶层发布开始时清除上一份异常中断快照；顶层发布结束时清理活动上下文。若 `Error` 中断，则在清理上下文前生成不可变诊断快照。

### 3.9 诊断模型

统一父接口：

```java
EventDiagnosticRecord
```

公共字段：

- `sequenceNumber`
- `eventType`
- `nestingLevel`

具体类型：

1. `ListenerFailure`
   - 监听器标识。
   - 结构化失败类型，至少 `LISTENER_FAILURE`。
   - 对应异常信息。
   - 事件类型、嵌套层级、顺序编号。

2. `EventRejection`
   - 拒绝原因。
   - 事件类型、尝试的嵌套层级、顺序编号。
   - 至少支持：
     - `MAX_NESTING_DEPTH_EXCEEDED`
     - `MAX_CALLBACK_COUNT_EXCEEDED`
     - `EVENT_ALREADY_PUBLISHED`

3. `EventNotificationProgress`
   - 快照监听器总数。
   - 成功通知数。
   - 失败数。
   - 未执行数。
   - 事件类型、嵌套层级、顺序编号。
   - 仅在通知未完成时生成。

所有诊断记录按全局 `sequenceNumber` 排序。拒绝与对应进度记录按发生顺序分别编号；回调次数超限时先记录 `EventRejection`，再记录 `EventNotificationProgress`。

`EventDiagnosticRecord` 不要求实现 `Serializable`。不强制统一 `toString()`。不额外提供诊断类型 getter，通过 `instanceof` 区分具体类型。事件类型名称的格式化由日志层负责。

### 3.10 EventPublishResult

`publish()` 始终返回不可变 `EventPublishResult`。

整体状态：

- `COMPLETED`：事件链没有监听器异常，也没有发布拒绝。
- `COMPLETED_WITH_ERRORS`：存在监听器异常，但没有发布拒绝。
- `REJECTED`：事件链中存在任何发布拒绝。即使同时存在监听器异常，整体状态仍为 `REJECTED`。

无监听器时返回 `COMPLETED`，通知数量为 `0`。

结果至少包含：

- 顶层事件类型。
- 整体状态。
- 监听器失败记录集合。
- 事件拒绝记录集合。
- 通知进度记录集合。
- 全部诊断记录集合（按顺序编号升序）。
- 最大嵌套深度配置值。

集合必须防御性复制并不可修改。

便捷判断：

- `isSuccessful()`
- `hasErrors()`
- `isRejected()`

不提供：

- 成功率。
- 总回调成功率。
- 全局已发布事件数量。
- 已完成事件数量。
- 被拒绝事件数量的独立冗余 getter。
- 事件类型全集查询。
- 全局监听器数量。

**统计口径约束：** 专用失败、拒绝和进度集合覆盖整条顶层事件链，包括嵌套事件；通知进度只记录未完成事件。不要把顶层事件的监听器快照数量与整条事件链的失败集合大小混为同一口径。若实现需要暴露顶层事件自身的通知统计，必须使用明确标注为“顶层”的字段，不得让其与嵌套汇总集合产生歧义。

### 3.11 Error 中断与诊断快照

- `Error` 不捕获、不伪装成普通监听器失败。
- `Error` 向调用者传播。
- `finally` 必须恢复发布上下文、嵌套深度和回调计数等内部运行状态。
- `Error` 中断前已产生的诊断记录必须保留。
- 通过独立不可变 `EventDiagnosticSnapshot` 提供最近一次异常中断的诊断信息。
- 快照包含：
  - 顶层事件类型。
  - 诊断记录集合。
  - 最大嵌套深度配置值。
  - 实际回调次数。
- 若没有可用快照，查询返回 `null`。
- 下一次顶层发布开始时清除旧快照。
- 嵌套发布不单独清除或覆盖快照。
- `dispose()` 清除异常中断快照。

### 3.12 线程与生命周期

线程：

- `EventPublisher` 不支持多线程并发发布。
- 构造实例的线程即 owner thread，生命周期内不变。
- 所有公开操作先检查调用线程；非 owner thread 抛出 `IllegalStateException`。
- `dispose()` 也要求 owner thread。
- 线程检查后再执行 disposed 状态检查。

生命周期：

- `dispose()` 清空监听器、去重记录和异常中断快照。
- 调用后发布器永久关闭，不允许重新启用；需要新实例。
- 重复调用 `dispose()` 安全。
- 关闭后注册、取消订阅、查询和发布均应抛出 `IllegalStateException`。
- `isDisposed()` 是生命周期状态查询，应允许在关闭后调用；它是关闭状态下的明确例外。
- 允许在监听器回调中调用 `dispose()`。
- `dispose()` 不取消当前发布已经创建的监听器快照；当前快照仍继续通知剩余监听器。
- dispose 后在回调中再次调用发布器公开 API，应按关闭规则抛出 `IllegalStateException`。若该异常未被监听器自行捕获，则作为该监听器抛出的 `Exception` 记录，外层快照继续通知。

---

### 3.13 EventDiagnosticSink 与故障隔离

`EventDiagnosticSink` 是行动完成事件的诊断接收口：

```java
public interface EventDiagnosticSink {
    void accept(EventPublishResult result);
}
```

规则：

- `ActionCoordinator` 只在 `EXECUTED` 行动的状态提交、`ActionResult` 创建并缓存、`ActionCompletedEvent` 正常返回 `EventPublishResult` 后调用 sink。
- 事件发布因 `Error` 中断而没有返回 `EventPublishResult` 时，不伪造结果，也不调用 sink；继续使用 `EventPublisher.getLastInterruptedSnapshot()`。
- sink 不得修改行动结果、回滚 `StoryState` 或再次扣除时间。
- sink 抛出普通 `Exception` 时，协调器捕获并交给注入的 `DiagnosticSinkFailureHandler`，随后仍返回已缓存 `ActionResult`。
- 故障处理器接口职责为接收并记录该异常；若处理器自身再抛出普通 `Exception`，使用最后保障的标准错误日志输出，不得改变行动结果。
- `Error` 不捕获，不转换成诊断故障。
- sink 不自动重试；同一 `requestId` 的缓存命中不重复调用 sink。
- 当前项目没有核心规则层统一日志抽象；`MainGame` 使用 `Gdx.app.log`。为保持规则与 LibGDX 分离，首版核心诊断故障处理默认使用 `java.util.logging`，应用层可在后续提供适配器；不得为此新增第三方依赖或修改 Gradle。

---

## 4. GameSession 生命周期

`GameSession` 是当前运行会话的生命周期边界，持有：

- 唯一的 `StoryState`。
- 唯一的不可变 `AbilityValues`。
- 对应的 `ActionCoordinator`。
- 对应的 `EventPublisher`。

### 4.1 创建

- 新游戏：先创建 `StoryState.newGame()`，从正式初始角色配置构造 `AbilityValues`，再使用同一引用创建协调器与发布器。
- 读档：先完整读取并验证存档中的 `StoryState` 和四项 `AbilityValues`，全部成功后才构造新会话协调器与发布器。
- 普通 Screen 切换或 UI 重建不得新建会话。
- `requestId` 缓存不进入存档；新会话创建新协调器即自然清空旧缓存。

### 4.2 active / closed 状态

- 会话构造完成后为 active；关闭后永久为 closed，不能重新启用。
- `isClosed()` 可在关闭后查询。
- `close()` 与 `dispose()` 表示同一幂等生命周期操作；重复调用安全。
- 关闭操作必须在 owner thread 调用。
- 关闭顺序固定为：标记 closed → 使本会话 `ActionCoordinator` 失效 → 调用 `EventPublisher.dispose()`。
- 关闭后协调器 `execute()`、`preview()` 和其他业务操作抛出 `IllegalStateException`。
- `GameSession.close()` 若检测到当前行动仍处于执行或发布阶段，必须拒绝并抛出 `IllegalStateException`；不得释放正在发布事件的会话。
- 包内受控失效入口由会话调用；不得向 UI 暴露可重新激活会话或清空旧缓存的公共开关。

### 4.3 会话替换

1. 在临时变量中完整构建并验证新会话。
2. 读取存档失败、属性非法或构造失败时保留旧会话，不创建半初始化活动会话。
3. 新会话成功后才切换当前会话引用，再关闭旧会话。
4. 监听器回调中请求新游戏或读档时，由应用层在当前行动调用栈完全结束后排队执行，不在回调栈中直接替换会话。
5. 新会话不得引用旧会话的协调器、发布器、`StoryState` 或 `AbilityValues`。

`MainGame` 当前仅创建 `PlaceholderScreen`，尚无语义化会话管理入口。未来接入时应遵守上述顺序，不在普通 Screen 生命周期中创建或销毁会话。`MainGame.dispose()` 必须确保活动会话在应用退出时关闭，但该接入不属于本轮文档任务。

---

## 5. 关键交互时序

### 5.1 正常行动完成

```text
ActionCoordinator
  -> owner-thread / session-active / not-reentrant checks
  -> requestId cache lookup
  -> ActionRegistry: find(actionId)
  -> PreconditionEvaluator: evaluate all conditions
  -> ActionCostResolver: resolve(baseTimeCost + matching costModifiers)
  -> TimeManager: evaluate(currentTime, resolvedCost)
  -> ActionEffectResolver: resolve success/failure or no-check branches
  -> ActionEffectApplier: prevalidate every possible branch on temporary state
  -> CheckResolver / CheckService: resolve and roll once (if required)
  -> ActionEffectApplier: apply actual branch atomically
  -> ActionCoordinator: create ActionResult
  -> ActionCoordinator: cache requestId -> ActionResult
  -> EventPublisher: publish(ActionCompletedEvent)
  -> listeners: synchronous callbacks
  <- EventPublisher: EventPublishResult
  -> EventDiagnosticSink: accept(EventPublishResult)
  <- ActionCoordinator: ActionResult
```

### 5.2 事件监听器异常

```text
EventPublisher
  -> Listener A: onEvent()
  <- throws Exception
  -> record ListenerFailure
  -> Listener B: onEvent()
  <- completes
  -> Listener C: onEvent()
  <- completes
  -> return COMPLETED_WITH_ERRORS
```

监听器异常不会撤销已经提交的行动状态，也不会导致其他监听器停止接收事件。

### 5.3 发布期间发生 Error

```text
ActionCoordinator
  -> ActionEffectApplier: commit
  -> create ActionResult
  -> cache requestId -> ActionResult
  -> EventPublisher: publish(event)
  -> Listener: throws Error
  -> EventPublisher: save EventDiagnosticSnapshot
  -> EventPublisher: finally cleanup
  <- Error propagates
```

后续以相同 `requestId` 重试时，应直接返回缓存的 `ActionResult`，不得再次执行行动。

### 5.4 时间归零交接

```text
ActionEffectApplier 提交 time_remaining = 0
  -> ActionResult 记录 timeZeroTriggered = true
  -> 缓存结果
  -> 发布 ActionCompletedEvent
  -> 诊断交接
  <- execute() 返回 ActionResult
章节流程控制器
  -> 检查 timeZeroTriggered 与 time_zero_processed
  -> 首次处理 EVT_TIME_ZERO_01
  -> 写入 time_zero_processed
  -> 才允许下一次玩家行动
```

事件监听器可以读取已经提交的 `StoryState`，但行动执行期间不得通过同一协调器重入下一行动。不得把“时间去零”误当成“剧情事件已处理”。

---

## 6. 与现有规则系统的集成约束

现有代码事实：

- `Ability.MECHANICS` 是真实常量名；文本中的“机械”是其展示名。
- `CheckService.roll(Ability, int attributeValue, int difficultyClass, int bonus)` 仍接收显式属性值；Action 层不得复制 D20 公式。
- `TimeManager.evaluate(int currentTime, int cost)` 无状态，返回 `TimeSpendResult`；不会自动设置 `time_zero_processed`。
- `StoryState` 保存时间、风险、警戒、NPC 信任、永久封印完整度、冲突结果、Flag、准备标记和四态线索；它不保存角色基础属性。
- `StoryState.Snapshot` 与 `restore()` 是全量验证后的原子替换原语。
- `StoryState.setConflictResolution()` 当前可任意覆盖非空值，未实现最终选择锁定；因此在 `FinalDecisionService` 可用前，不得向通用 ActionEffect 开放它。
- 项目当前使用 Java 17 toolchain 与 JUnit Jupiter 5.14.4；`core` 只额外声明 LibGDX 与测试依赖。实现不得擅自升级 Java/Gradle 或引入日志框架。
- `MainGame.create()` 当前只加载配置并创建 `PlaceholderScreen`，`MainGame.dispose()` 仅释放当前 Screen；尚无 `GameSession` 与会话级服务。
- 现有日志调用是 `Gdx.app.log()`，集中在 `MainGame` 与 `PlaceholderScreen`；核心事件/行动层没有共享日志接口，因此按本节规则采用 `java.util.logging` 默认后备。

集成要求：

1. 新增独立不可变 `AbilityValues`；不扩展 `StoryState` 来承载基础属性。
2. `CheckResolver` 从同一会话的 `AbilityValues` 取值，再调用现有 `CheckService`。
3. `ActionCostResolver` 负责 `baseTimeCost + costModifiers`；`TimeManager` 不读取剧情 Flag。
4. 复用 `StoryState` 现有字段和校验规则，不绕过 setter/方法直接写内部数据。
5. 线索状态与剧情 Flag 保持独立，不自动互相推导，不恢复 `ClueManager`。
6. `time_zero_processed` 与 `timeRemaining` 保持独立；协调器只返回 `timeZeroTriggered`。
7. UI 只接收过滤后的 `ActionPreview`；不得直接拼接多次 `StoryState` mutator 形成行动事务。
8. 普通行动通过 `ActionEffectApplier` 提交；最终选择通过 `FinalDecisionService` 及其受保护状态入口提交。
9. 存档和初始化可按既有规则恢复 `StoryState` 与 `AbilityValues`；恢复操作不代表重新执行行动。

---

## 7. 分阶段实现顺序

每阶段只实施一个清晰范围，先测试再进入下一阶段：

1. **事件基础模型**：`GameEvent`、`EventListener<T>`、监听器注册/注销/快照广播。
2. **事件诊断**：`EventPublishResult`、诊断记录、既定 sequenceNumber。
3. **嵌套、预算、生命周期**：深度 16、回调 256、弱引用身份去重、owner thread、dispose、`Error` 中断快照。
4. **诊断故障隔离**：`EventDiagnosticSink`、`DiagnosticSinkFailureHandler`、`java.util.logging` 默认后备。
5. **GameSession 骨架**：持有 StoryState、AbilityValues、协调器、发布器；实现 idempotent close 和两阶段替换所需接口。属性合法范围的未决项须在此阶段前解决。
6. **Action 基础模型**：请求、定义、成本修正、前置条件、检定配置、效果、预览、结果、构造时冻结的 Registry。
7. **只读解析器**：前置条件、动态成本、AbilityValues 到 CheckService 的检定参数、效果分支。
8. **预验证与原子应用器**：临时快照、双分支预验证、严格范围、原子 restore。
9. **ActionCoordinator**：execute/preview、owner thread、禁止重入、先预验证后掷骰、requestId 缓存、事件与诊断时序。
10. **FinalDecisionService 首个独立阶段**：先设计受保护转换 API和测试，再实现锁定规则；不得并入通用 ActionEffect。
11. **集成与回归**：覆盖本章测试清单、错误路径、会话替换和读档。

不得因为后续阶段需要而提前实现章节脚本、正式占位行动或未定义的剧情 Flag。

---

## 8. 必须覆盖的测试

### 8.1 AbilityValues、StoryState 与 CheckService

- `Ability` 四项真实常量完整对应；机械常量为 `MECHANICS`。
- 新游戏的原型值可正确构造为 14/12/12/10，并保持不可变。
- 每项值满足未来正式确认的合法范围；缺失项、null 和能力对象修改均不可能。
- 非法属性值被拒绝，且不会进入 `CheckService`。
- `CheckResolver` 从同一会话的 `AbilityValues` 读取值，并把正确的 `ability`、`attributeValue`、DC、bonus 传给 `CheckService.roll()`。
- `AbilityValues` 与 `StoryState` 分开快照、保存和恢复；四项不完整或非法时整体恢复失败且旧会话不变。
- 普通 `ActionEffect` 无法修改 `AbilityValues`。
- `StoryState.Snapshot.restore()` 全量验证和原子替换仍保持；线索四态与 Flag 相互独立。

### 8.2 ActionDefinition、成本与 Registry

- 有检定定义要求 `checkDefinition != null`、`noCheckEffects` 为空；success/failure 可为空。
- 无检定定义要求 success/failure 为空并使用 `noCheckEffects`；该列表可为空。
- null 字段、null 列表元素、非法 DC、负基础成本及非法列表组合在构造时拒绝。
- 注册表接收完整集合后冻结；null 定义、空白 ID、归一化后重复 ID 被拒绝；无运行时增删。
- 动态成本单条命中、未命中、多条累加、负 delta、零成本、正负混合均正确。
- 成本修正按定义顺序全部评估；不采用首条优先。
- 溢出和最终负成本在掷骰、扣时、发布前被拒绝。
- 不同 `actionId` 的相同条件遵循纯数据规则，不存在按 `actionId` 的特殊成本分支。
- preview 与 execute 对同一状态解析出相同成本；状态变化后 execute 重新计算。
- 隐藏成本条件不会通过异常消息或 UI 过滤结果泄露。

### 8.3 行动效果、预验证与 ActionCoordinator

- 未知 action ID 不掷骰、不扣时、不改状态。
- 任一前置条件不满足时不掷骰、不扣时、不改状态；全部不满足原因均可被内部收集。
- 时间不足不掷骰、不扣部分时间、不改状态、不发布事件。
- 无检定行动不调用骰子服务，不伪造 `CheckResult`。
- 有检定行动只调用 `CheckService.roll()` 一次，并分别正确解析成功/失败效果。
- 检定成功和失败都支付同一已解析成本并应用正确的一支效果；流程状态仍为 `EXECUTED`。
- 有检定行动预验证成功、失败两个可能分支；无检定行动预验证 `noCheckEffects`。
- 任一可能分支的严格范围效果非法时，在掷骰前拒绝；骰点调用数、时间消耗、状态变化和事件发布均为零。
- 任一预验证失败不修改原状态，也不缓存 ActionResult。
- 同一分支多个效果按顺序应用，后项基于前项临时结果。
- 实际分支提交失败时原 `StoryState` 不变。
- 线索前置条件使用集合包含判断；`FOUND + USED` 合法，`UNDERSTOOD`、`VERIFIED`、`USED` 之间无顺序约束。
- 重复添加线索状态幂等；未获得线索不能直接添加后三种状态；重复获取不重置已有状态。
- 线索状态变化不自动设置任何 StoryFlag。
- `MarkPreparedFlag` 只添加、重复添加幂等，不存在 false/清除分支。
- preview 不掷骰、不扣时、不改状态、不发布事件、不调用诊断 sink、不写 requestId 缓存。
- preview 不泄露隐藏条件、隐藏 DC 或内部异常；execute 不复用旧 preview。
- 相同 requestId 重复调用只返回首次结果，不重新检查、不重新掷骰、不扣时、不发布事件；不同 actionId 也返回第一次结果。
- 不同 requestId 可发起新逻辑请求；新会话清空缓存；普通 Screen 重建不清空。
- 未知行动、前置条件失败、时间不足和时间成功行动等所有正常结果均按 requestId 缓存。
- 首先验证 owner thread、会话状态和禁止重入；非 owner/closed/reentrant 调用在任何副作用前失败。
- `executing` 期间监听器重入同一协调器 execute/preview 均抛出 `IllegalStateException`，即使 requestId 已缓存。
- 状态提交后、事件发布前 ActionResult 已缓存。
- ActionResult 正确包含 `timeSpent`、`timeRemainingAfterAction` 与 `timeZeroTriggered`。
- 时间为正到 0 时 `timeZeroTriggered == true`；原本为 0 的零成本行动为 false；ActionResult 不设置 `time_zero_processed`。
- 事件监听器普通异常不回滚行动状态；Error 传播但缓存保留；相同 requestId 后续不重放行动。

### 8.4 DiagnosticSink 与 EventPublisher

- `EventPublishResult` 正常返回后交给 sink；`Error` 中断不假造结果、不调用 sink。
- sink 抛出普通 Exception 时交给故障处理器，调用方仍获得已完成的 ActionResult，状态不回滚。
- 故障处理器再次抛普通 Exception 时由最后保障日志记录，ActionResult 不变。
- `Error` 不被 sink 故障处理吞掉。
- 不自动重试 sink；同 requestId 缓存命中不重复调用。
- 按注册顺序通知；同事件类型下对象和 listenerId 唯一；不同事件类型允许同 listenerId。
- 发布期间注册/取消/清空只影响下次发布；取消自身不影响当前快照。
- Exception 后继续通知其他监听器；Error 向外传播并生成中断快照。
- 嵌套发布深度优先同步完成；默认深度 16，第 17 层拒绝；深度为 1 只允许顶层。
- 单顶层链共享回调预算 256；可为 1；耗尽后产生拒绝与进度；多个未完成事件各有进度。
- 同一事件对象按身份只发布一次；内容相同但对象不同可发布；弱引用清理不破坏身份语义。
- dispose 期间当前快照继续通知；关闭后的公开操作失败；`isDisposed()` 可查询；owner-thread 检查优先。
- 每链诊断编号连续升序；嵌套失败、拒绝和进度汇总到顶层结果。

### 8.5 GameSession 与 FinalDecisionService

- 新游戏、成功读档各自构建单会话，`StoryState`、`AbilityValues`、协调器、发布器引用归属一致。
- 普通 Screen 切换、UI 重建不换会话、不清 requestId 缓存。
- close/dispose 幂等；关闭后协调器 execute/preview 抛 `IllegalStateException`；published 回调中关闭被拒绝。
- 新会话完整构建成功后才替换旧会话；读档或校验失败保留旧会话。
- 回调中请求替换由应用层排队，不在当前发布栈中释放会话。
- `requestId` 缓存按会话隔离，不进入 StoryState、AbilityValues 或存档。
- FinalDecisionService 只允许 `UNDECIDED` 首次写入最终值；重复选择、改成另一结局或重置回 `UNDECIDED` 均被拒绝。
- `RECONSTRUCTION` 逐项验证 `STORY_DESIGN.md` 8.4 的五个正式条件；任何一项不满足都保持 `UNDECIDED` 并能说明缺少条件。
- 阈值只引用 `MINIMUM_OPERATIONAL_INTEGRITY` 名称，不在 Action/Event 规格中复制数值；永久 `sealIntegrity` 与战斗临时值隔离。
- 读档恢复已锁定的 `conflictResolution` 不可重新选择或重复结算。

---

## 9. 实施安全要求

**在任何后续代码修改前必须重新执行 `git status --short`，并保留当前工作区全部用户修改和未跟踪文件。**

Codex 必须遵守：

- 不得执行 `git reset`、`git clean`、`git checkout`、`git restore`。
- 不得使用 `git add .`。
- 不得覆盖、删除、回滚此前用户工作。
- 未经明确授权不得提交、推送、修改 Gradle/Wrapper/JDK 或引入第三方依赖。
- 每阶段只实现一个明确边界，先检查相关源码和测试。
- 不确定 API 或规则时先报告，不得把猜测写成既定事实。
- 每阶段运行与本阶段相关的测试；合适时运行完整测试、完整 build 和 `git diff --check`。
- 不得声称未实际执行的测试或构建已经通过。

---

## 10. 尚需在实现前核定的事项

1. **AbilityValues 的正式合法范围（阻塞 Action 属性路径）。** 当前 `GAME_DESIGN.md` 3.1 只给出四项原型初始值，没有定义合法上限；现有 `CheckService` 仅给出 `attributeValue >= 1`。必须先由项目负责人明确正式范围，才能实现完整构造验证和相关测试。不得把 1 当作唯一规则，也不得自行添加上限。
2. **FinalDecisionService 的受保护 StoryState API。** 规则与五项条件已经确定，但当前 `setConflictResolution()` 可任意覆盖。实现该阶段前必须设计并批准受保护转换入口或收窄原 setter，确保通用 Action 路径不可绕过；本规格不擅自确定 Java 方法签名。
3. **GameSession 接入 MainGame 的顺序。** 会话语义和替换规则已确定；具体在何时创建、如何排队会话替换要等实现阶段结合现有 Screen 生命周期决定，不得在本轮改代码。
4. **诊断日志适配。** 当前项目没有核心统一 logger；首版以 `java.util.logging` 保证规则独立。未来若需要接入 `Gdx.app.log`，可通过适配器完成，不能把 LibGDX 类型渗入纯规则对象。
5. **事件类型参数的具体 Java 表达。** 规格已固定“只订阅具体事件类型、不支持父接口”，实现时应选择能表达该约束的类型令牌和泛型签名；该实现选择不得改变既有事件规则。

除第 1 项外，Action/Event 的已知设计阻塞已经收敛。若实现时发现源码事实与上述条目冲突，应停止对应阶段并报告。

---

## 11. 完成标准

本规格对应实现只有在以下条件全部满足时才算完成：

- `AbilityValues` 的归属、构造、只读查询、存档恢复和范围验证符合正式规则。
- 动态成本支持条件修正、累加、负修正、溢出保护、零成本和预览/执行一致。
- 效果在任何掷骰或提交前完成所有可能分支预验证。
- 线索使用集合语义，Flag/准备标记行为不自动推导或越界。
- 通用 ActionEffect 不修改最终选择和角色基础属性。
- 最终选择只能从 `UNDECIDED` 单向前进，五项 C 条件来自正式剧情文档。
- `ActionResult` 传递完整时间归零信号，协调器不擅自处理归零剧情。
- owner thread、禁止重入、会话关闭和两阶段替换有效。
- requestId 幂等按会话生效，缓存先于事件和诊断，缓存命中不重复副作用。
- DiagnosticSink 异常被隔离并记录，不改变已提交行动。
- EventPublisher 的快照通知、嵌套、预算、弱引用身份去重、Error 快照和生命周期规则完整。
- 第 8 节测试全部实现并通过；完整测试、构建和 `git diff --check` 通过。
- 既有用户工作区修改得到保留。
