# ActionCoordinator / EventPublisher 架构决策与行动模型补充规格

> 文档状态：设计基线（供 Codex 实现前阅读）
> 版本：1.1（整合 Implementation Blockers Resolution v1.1）
> 日期：2026-12-19
> 适用项目：《最后一班钟声》
> 依据：`ActionCoordinator_EventPublisher_Technical_Spec.md`、`ActionCoordinator_EventPublisher_Implementation_Blockers_Resolution_v1.1.md`、`IMPLEMENTATION_GAP_REVIEW.md` 及项目负责人已确认的设计决策
>
> 本文保留架构决策沿革。最新完整编码合同已整合至 `ActionCoordinator_EventPublisher_Technical_Spec.md`；本文澄清决策出处，不另行定义与该技术规格冲突的规则。本文不授权 Codex 立即实施代码，也不授权其覆盖现有文件。

---

## 1. 本文目标

本文件处理实现差异审查中的 D-01、D-03、D-04、D-05、D-06、D-07，并固定首版 Action 数据模型边界：

- 明确 `GameSession` 的生命周期与对象所有权。
- 明确 `ActionDefinition`、前置条件、检定配置和效果的组成。
- 明确行动检定失败后的时间成本规则。
- 明确 `EventPublishResult` 诊断的消费出口。
- 明确 `ActionCoordinator` 与 `EventPublisher` 的线程约束。
- 规定旧架构文档的后续同步要求。
- 给出不绑定具体章节剧情的最小行动定义示例。

本文件不设计完整章节脚本，不增加新的剧情事实，不改变已有 D20 公式、时间规则或 `StoryState` 字段定义。

### 1.1 v1.1 后续决策索引

当前文件原有编号为 D-01、D-03 至 D-07，没有 A-01 至 A-170 条目。本次保留全部既有编号和内容，不伪造不存在的编号；后续已确定决策继续使用新编号：

| 决策 | 主题 | 详细权威规则 |
|---|---|---|
| D-08 | 独立不可变 `AbilityValues`，不扩展 `StoryState` | Technical Spec 2.3、2.4、6 |
| D-09 | `baseTimeCost + costModifiers` 动态成本 | Technical Spec 2.5 |
| D-10 | 线索状态集合包含/添加语义 | Technical Spec 2.6 |
| D-11 | 通用 ActionEffect 禁止修改 `conflictResolution` | Technical Spec 2.12 |
| D-12 | `MarkPreparedFlag` 只增不减 | Technical Spec 2.6 |
| D-13 | 所有可能效果分支在掷骰前预验证 | Technical Spec 2.7 |
| D-14 | `ActionResult` 传递时间归零信号且行动禁止重入 | Technical Spec 2.8、2.9、2.11 |
| D-15 | DiagnosticSink 故障由独立处理器隔离 | Technical Spec 3.13 |
| D-16 | GameSession 两阶段关闭、替换与 active/closed 生命周期 | Technical Spec 4 |
| D-17 | ActionDefinition 构造不变量、隐私字段和 Registry 冻结 | Technical Spec 2.4 |

## 2. 已确认的架构决策

### 2.1 D-03：引入 GameSession

**决策：采用 `GameSession`，每次开始新游戏或读取存档时创建新的会话实例。**

`GameSession` 是一次运行中游戏会话的生命周期边界，统一持有：

- `StoryState`
- `AbilityValues`
- `ActionCoordinator`
- `EventPublisher`

上述对象必须属于同一个会话。`ActionCoordinator` 与 `EventPublisher` 不得引用另一个会话的 `StoryState` 或 `AbilityValues`。

建议结构：

```text
GameSession
 ├── StoryState
 ├── AbilityValues
 ├── ActionCoordinator
 └── EventPublisher
```

生命周期规则：

1. 新游戏：创建新的 `GameSession`，初始化新的 `StoryState`，再创建对应的协调器和发布器。
2. 读取存档：创建新的 `GameSession`，先恢复存档状态，再创建对应的协调器和发布器。
3. 会话替换：在临时变量中完整构建并验证新会话后，才替换旧会话；读档或构建失败保留旧会话。切换后关闭旧会话。
4. `requestId` 去重记录只存在于当前 `ActionCoordinator` 实例中。新建会话即自然清空，不把该缓存写入 `StoryState` 或存档。
5. 普通 Screen 切换、界面重建不得创建新会话，也不得清空 `requestId` 缓存。
6. `GameSession` 不承担章节流程、剧情节点跳转或 UI 绘制职责。
7. 会话有 active/closed 生命周期；`close()`/`dispose()` 幂等并在 owner thread 调用。关闭顺序为标记 closed → 使协调器失效 → dispose 发布器；行动执行或发布期间拒绝关闭。
8. 监听器回调中请求替换由应用层在当前行动调用栈退出后排队，不得中途释放正在发布事件的会话。

`GameSession` 的构造和初始化必须避免对象引用不一致。由会话创建流程先创建唯一的 `StoryState` 与 `AbilityValues`，再将同一引用注入 `ActionCoordinator`；`EventPublisher` 由会话持有。不得让 `ActionCoordinator` 私自创建第二份状态或角色属性。

### 2.2 D-05：检定失败仍支付解析后的行动时间成本

**决策：只要行动通过前置条件、成本预验证与时间可用性检查，并实际执行了 D20 检定，检定成功或失败都支付该行动由 `baseTimeCost` 与全部命中的 `costModifiers` 解析后的总成本。**

结果分流：

- 检定成功：支付成本，并应用成功效果。
- 检定失败：支付成本，并应用失败效果。
- 无需检定的行动：支付成本，并应用该行动定义的无检定效果路径。
- 前置条件不满足：不掷骰、不支付时间、不应用效果。
- 时间不足：不掷骰、不支付部分时间、不应用效果。
- 未知行动：不掷骰、不支付时间、不应用效果。

“检定失败”是游戏规则上的失败，不代表行动执行流程异常。若检定已正常完成，`ActionResult` 的流程状态仍可为 `EXECUTED`，并通过 `CheckResult` 表达检定成功与否。

首版不支持行动定义自行覆盖“检定失败是否扣时间”。如未来确有特殊行动需要不同规则，应单独提出规格变更，不允许实现者自行添加隐式例外。

### 2.3 D-06：EventPublishResult 诊断消费出口

**决策：采用独立的诊断接收接口（DiagnosticSink），不把 `EventPublishResult` 塞入 `ActionResult`。**

目的：

- 保留 `ActionResult` 作为行动执行结果，不与事件系统诊断耦合。
- 不丢弃监听器异常、事件拒绝和通知进度等诊断。
- 让应用层决定诊断最终写入日志、开发控制台或测试收集器。

建议接口职责：

```java
public interface EventDiagnosticSink {
    void accept(EventPublishResult result);
}
```

接口名称可在实现时按项目命名规范微调，但职责不得改变。

规则：

1. `EventPublisher.publish()` 仍返回不可变 `EventPublishResult`。
2. `ActionCoordinator` 在发布 `ActionCompletedEvent` 后，将正常返回的 `EventPublishResult` 交给注入的 `EventDiagnosticSink`。
3. 诊断接收器不得改变行动执行结果或回滚已提交的 `StoryState`。
4. 诊断接收器自身抛出的普通 `Exception` 交由独立 `DiagnosticSinkFailureHandler`；故障处理器记录后，协调器仍返回已缓存结果。处理器自身再次抛普通异常时由最后保障日志记录。不得回滚状态或让调用方收到行动失败。
5. `Error` 不应被伪装成普通诊断失败；遵循原规格的 `Error` 传播规则。
6. 同一 `requestId` 缓存命中时不重复发布事件、不重复调用 sink；sink 不自动重试。
7. 不要求在 `ActionResult` 中复制诊断内容，也不增加对监听器失败的游戏内反馈。
8. 当前项目没有核心统一 logger；首版默认 `java.util.logging`，未来可在应用层适配 `Gdx.app.log`，不增加第三方依赖。

若发布因 `Error` 中断而没有正常返回 `EventPublishResult`，沿用原规格的 `EventDiagnosticSnapshot` 中断快照机制；不能假造一个正常发布结果。

### 2.4 D-07：ActionCoordinator owner-thread 约束

**决策：`ActionCoordinator` 与 `EventPublisher` 一样采用创建线程（owner thread）约束。**

规则：

1. 构造时记录当前线程为 owner thread。
2. 所有会读取或改变协调器会话执行状态的公开方法，必须在 owner thread 调用。
3. 非 owner thread 调用时抛出 `IllegalStateException`。
4. 至少覆盖 `execute()`、`preview()`、会话关闭失效检查以及任何公开的会话状态方法。
5. 检查必须发生在任何骰点调用、状态读取副作用、时间扣除或事件发布之前。
6. `ActionCoordinator` 不承诺线程安全，不通过锁或并发容器把它改造成多线程服务。
7. `EventPublisher` 继续遵循原规格的 owner-thread 约束。两者应由同一游戏主线程创建和使用。
8. `execute()` 执行和发布当前行动期间设置 `executing` 标志；同一协调器上的 `execute()`/`preview()` 重入一律抛出 `IllegalStateException`，不得以缓存命中绕过重入保护。

`GameSession` 的创建、行动执行和事件发布应位于游戏主线程。后台资源加载如需多线程，不得直接调用上述会话规则服务。

## 3. D-01：旧架构文档同步要求

差异审查指出 `ARCHITECTURE.md` 中仍存在旧职责描述：

- 旧 `TimeManager` 描述把状态读取、扣时、事件通知和防重复处理混在一起。
- 旧 `ClueManager` 描述与当前 `StoryState` 直接管理线索状态的实现不一致。

本次统一修订已按以下职责同步 `ARCHITECTURE.md`；后续修改不得回退：

| 组件 | 权威职责 |
|---|---|
| `TimeManager` | 无状态时间评估；输入当前时间与成本，返回是否可支付及结果；不持有 `StoryState`，不直接扣除状态 |
| `StoryState` | 保存时间、剧情数值、Flag、线索状态等持久状态；通过 Snapshot/restore 支持完整状态恢复 |
| `ActionCostResolver` | 根据行动定义与当前状态解析本次行动成本；不修改状态 |
| `ActionEffectApplier` | 在临时状态副本中应用时间支付和效果，验证后原子提交 |
| `ActionCoordinator` | 协调一次行动的前置条件、时间判断、检定、效果解析、原子应用和事件发布 |
| `GameSession` | 持有一次会话的 StoryState、AbilityValues、ActionCoordinator、EventPublisher，并管理 active/closed 生命周期 |
| `EventPublisher` | 发布游戏事件、管理监听器与发布诊断；不承担剧情状态管理 |

不得重新引入 `ClueManager`，不得将旧版有状态 `TimeManager` 职责写回架构文档。

本节仅记录已同步的职责口径；不授权实现相关 Java 类型。

## 4. Action 数据模型

### 4.1 总体原则

`ActionDefinition` 是一条可复用的行动规则定义，不是一次行动的执行结果，也不是剧情脚本。

它必须是不可变对象；创建时完成参数验证。`ActionCoordinator` 只读取定义并协调执行，不根据 `actionId` 编写剧情分支。

首版数据流：

```text
ActionRequest
    │ requestId + actionId
    ▼
GameSession / ActionRegistry
    │ 会话有效、非重入、ActionDefinition
    ▼
PreconditionEvaluator ──失败──> ActionResult（缓存，不掷骰）
    │ 通过
    ▼
ActionCostResolver（baseTimeCost + 命中 costModifiers）
    │
    ▼
TimeManager.evaluate ──不足──> ActionResult（缓存，不掷骰）
    │ 足够
    ▼
ActionEffectResolver（解析成功/失败或 noCheck 全部可能分支）
    │
    ▼
ActionEffectApplier（在独立临时状态上预验证所有分支）
    │ 任一分支非法 -> 掷骰前配置/规则错误
    ▼
CheckResolver（从前述成功/失败分支选择前实际掷骰）
    │
    ▼
ActionEffectApplier（应用实际分支并原子提交）
    │
    ▼
ActionResult（创建并缓存）→ EventPublisher → EventDiagnosticSink → 返回
```

预览不得掷骰或修改状态；必须重新读取当前状态并重新计算，不得把预览结果当作执行授权。

### 4.2 ActionDefinition 与 Registry

首版定义至少包含：

| 字段 | 类型/含义 | 约束 |
|---|---|---|
| `actionId` | String | 非 null、trim 后非空；归一化后注册表内唯一 |
| `baseTimeCost` | int | 基础时间成本，必须 >= 0 |
| `costModifiers` | 不可变列表 | 每项为 ActionPrecondition + int delta；允许为空 |
| `preconditions` | 不可变列表 | 全部 AND；允许为空 |
| `checkDefinition` | 可选检定定义 | null 表示无检定 |
| `successEffects` | 不可变效果列表 | 有检定的成功分支；允许为空 |
| `failureEffects` | 不可变效果列表 | 有检定的失败分支；允许为空 |
| `noCheckEffects` | 不可变效果列表 | 仅无检定行动使用；允许为空 |
| `isCheckInfoPublic` | boolean | 是否公开 DC/检定信息 |
| `isPreconditionFailureReasonPublic` | boolean | 是否公开具体前置失败原因；单条条件更严格时服从隐藏 |

构造不变量：

- 有检定：`checkDefinition != null`，`noCheckEffects` 必须为空；success/failure 可为空。
- 无检定：`checkDefinition == null`，success/failure 必须为空；使用 `noCheckEffects`，可为空。
- 所有列表防御性复制，不能为 null，也不能含 null 元素；顺序有规则意义。
- `ActionRegistry` 构造时接收完整定义集合，验证非 null 和 ID 唯一后冻结；不提供运行时增删。

动态成本按列表顺序评估所有命中项并累加；使用溢出安全运算。负 delta 合法，最终成本小于 0 或溢出是配置错误；成本为 0 合法。禁止按 `actionId` 编写特殊成本规则。preview 与 execute 必须使用同一解析器，execute 重新计算。

### 4.3 AbilityValues 与检定定义

属性值不加入 `StoryState`。`GameSession` 持有唯一、不可变的 `AbilityValues`，四项真实枚举为 `PERCEPTION`、`PERSUASION`、`KNOWLEDGE`、`MECHANICS`。

检定定义只包含：

- `ability`；
- `difficultyClass >= 1`；
- `bonus`，可负、零或正。

`CheckResolver` 使用 `abilityValues.getValue(ability)` 得到属性值，再调用 `checkService.roll(ability, attributeValue, dc, bonus)`。UI 不得在执行时传入任意属性值，Action 层不得复制 D20 公式。

初始原型为 14/12/12/10，属待平衡参数。`GAME_DESIGN.md` 当前未定义统一合法上限，`CheckService` 只规定 `>=1`；`AbilityValues` 的完整范围验证仍是实现阻塞项，不能自行猜测上限。

### 4.4 ActionPrecondition

前置条件采用明确可枚举类型，不使用任意 Lambda、脚本字符串或反射表达式。首版条件族包括：

- StoryFlag 是否等于指定布尔值。
- PreparedFlag 是否存在或不存在。
- 指定线索状态集合是否包含指定 `ClueStatus`。
- `riskLevel`、`enemyAlert`、`npcTrustMare`、`sealIntegrity`、`timeRemaining` 的数值比较。

线索不建立等级：`FOUND` 是其他三种状态的必要前置，但后三者相互独立。条件使用集合包含判断，不使用 ordinal 或 `>=`。

`PreconditionEvaluator` 只读、全部 AND、收集全部失败原因；预览和执行共用语义，执行必须重新评估。原因有稳定公开代码/描述，并服从整体及单条隐藏元数据。

### 4.5 ActionEffect

通用效果只允许：

| 效果类别 | 操作语义 | 验证要求 |
|---|---|---|
| StoryFlag | 设置或清除指定枚举 Flag | Flag 合法 |
| MarkPreparedFlag | 添加指定 `PreparedFlag`，重复幂等 | 只增不减，不提供 false/清除 |
| AcquireClue | 获取线索 | 重复获取不重置已有状态 |
| AddClueStatus | 只添加指定 `ClueStatus` | 除 FOUND 外须已有 FOUND；不删除其他状态；重复幂等 |
| 风险/警觉/NPC 信任 | 严格整数增减 | 最终值 0–3 |
| 永久 `sealIntegrity` | 严格整数增减 | 最终值 0–100；不涉及战斗临时值 |

通用效果**禁止**修改 `conflictResolution` 和角色基础属性，不自动由线索推导 StoryFlag，不自动夹限。数值越界属于规则/配置错误，必须在掷骰前通过所有可能分支的预验证发现。

效果按列表顺序应用到临时状态，后项看到前项结果。成功和失败预验证必须各自从同一原始快照出发，不能共用前一个分支的临时结果。

### 4.6 ActionEffectResolver

只读解析器输入定义、当前状态及可选检定结果，输出不可变效果序列：

- 有检定但尚未掷骰时，解析成功与失败两个可能列表，供预验证。
- 无检定行动解析 `noCheckEffects`。
- 实际掷骰后只选择一个分支，永不混合成功和失败效果。
- 不修改状态、不扣时间、不掷骰。

### 4.7 ActionEffectApplier

1. 从原 `StoryState` 获取 Snapshot。
2. 为成功/失败或 noCheck 的每个可能分支分别创建临时状态并恢复同一 Snapshot。
3. 在各临时状态模拟 TimeManager 已确认的支付，按顺序应用效果。
4. 验证任一分支全部合法；若非法，在掷骰前作为配置/规则错误拒绝。
5. 预验证通过后由协调器掷骰（如需），选择实际分支。
6. 在临时状态应用实际成本和效果，验证完整合法。
7. 通过原对象 `StoryState.restore(staged.snapshot())` 原子提交，保持对象引用。

预验证和提交失败不得调用原对象 restore，不得发布事件。禁止先在原对象扣时或逐项修改。应用器不负责掷骰、条件或事件。

## 5. 无检定行动的处理

无检定行动是正式支持的行动类型，不是特殊 hack：

- `checkDefinition == null` 表示无需 D20。
- 通过前置条件和时间可用性检查后，直接解析 `noCheckEffects`。
- 先在临时状态预验证 `noCheckEffects`，通过后才通过 `ActionEffectApplier` 原子支付时间并应用效果。
- `ActionResult` 应明确表示本次没有进行检定；`CheckResult` 不得伪造。
- 预览应显示“无需检定”，不得显示虚构 DC。

## 6. 最小定义示例（仅用于锁定模型）

以下示例是数据结构示意，不是正式章节内容，不代表游戏中已确定存在该行动：

```text
ActionDefinition
  actionId: "sample.inspect_mechanism"
  baseTimeCost: 1
  costModifiers:
    - condition: EnemyAlertAtLeast(2)
      delta: +1

  preconditions:
    - 假想枚举常量 SampleAreaAccessible（equals=true）

  checkDefinition:
    ability: MECHANICS
    difficultyClass: 12
    bonus: 0

  successEffects:
    - SetStoryFlag(假想枚举常量 SampleMechanismUnderstood, true)
    - AdjustRiskLevel(-1)

  failureEffects:
    - AdjustRiskLevel(+1)

  noCheckEffects:
    - （该行动有检定，因此此列表为空）
```

此示例只用于说明：
- 行动 ID 与剧情内容分离。
- 前置条件是独立数据。
- 成本修正条件与禁止执行的前置条件分离。
- 检定配置不保存骰点。
- 成功/失败效果是显式列表。
- 时间成本不重复写进效果列表。

示例中的 `Sample*` 只表示假想枚举常量，不表示应支持动态字符串 Flag。实现时不得将 `sample.*` 或示例 Flag 写入正式注册表，除非项目负责人另行决定；真实机械属性枚举为 `MECHANICS`。

## 7. ActionPreview 与隐藏信息

`preview()` 不掷骰、不支付时间、不修改状态。预览内容至少应包括：

- 行动是否存在。
- 前置条件是否满足及可公开原因。
- 已解析时间成本。
- 当前时间是否足够。
- 是否需要检定。
- 可公开展示的检定信息（属性、公开 DC 等）。
- 是否允许执行。

隐藏信息规则：

1. `ActionDefinition` 至少提供 `isCheckInfoPublic` 与 `isPreconditionFailureReasonPublic`；单条条件可以要求更严格隐藏。
2. 隐藏条件不得通过失败原因、预览字段、异常消息或调试文本泄露给游戏 UI。
3. `ActionPreview` 不得包含骰点、未来检定结果或随机预测。
4. `execute()` 不得信任旧的 `ActionPreview`；必须重新解析。
5. 对外公开 DTO 与内部诊断信息应分离，不能把完整定义对象直接交给 UI。

首版只实现公开/隐藏元数据的最小布尔标记；不要在此阶段设计复杂权限系统。

## 8. ActionResult 与流程状态补充

`ActionResult` 至少区分：

- `EXECUTED`：行动流程完成并提交状态；不代表 D20 成功。
- `UNKNOWN_ACTION`：注册表中不存在行动。
- `PRECONDITION_NOT_MET`：一个或多个前置条件未满足。
- `INSUFFICIENT_TIME`：当前时间不足。
- `EXECUTION_ERROR`：保留名称供未来明确分为可预期游戏分支的错误使用；首版不产生该结果。

检定结果独立通过 `CheckResult` 表达：

- `EXECUTED + CheckResult.success == true`：检定成功。
- `EXECUTED + CheckResult.success == false`：检定失败，但行动正常执行，成本和失败效果已提交。
- `EXECUTED + 无 CheckResult`：无检定行动正常执行。

未知行动、前置条件失败、时间不足不得出现伪造的 `CheckResult`。

时间与归零字段：

- `timeSpent`。
- `timeRemainingAfterAction`。
- `timeZeroTriggered`：本次成功支付使时间从正数变为 0 时为 true，原本为 0 的零成本行动不置 true。
- `ActionResult` 不设置 `time_zero_processed`；章节流程控制器收到结果后负责归零事件。

行动提交后的顺序固定为：缓存结果 → 发布 `ActionCompletedEvent` → `EventDiagnosticSink` → 返回 `ActionResult` → 流程控制器处理时间归零。执行和发布期间禁止同一协调器重入。

## 9. 包结构建议

在不移动现有类的前提下，新增：

```text
game
├── rules/       # 现有规则层，保持现有类位置
├── session/     # GameSession
├── action/      # Action 请求、定义、解析、应用和协调
└── event/       # 游戏事件、监听器、发布器和诊断
```

不得为了“统一风格”擅自移动 `game.rules` 现有类。包结构调整若影响现有引用，必须单独提出并获批。

## 10. 建议实施阶段

Codex 应按阶段执行，不得一次性大规模实现：

1. **事件基础模型**——`GameEvent`、`EventListener`、监听器注册/注销/快照广播。
2. **事件诊断与故障隔离**——发布结果、诊断记录、`EventDiagnosticSink`、故障处理器。
3. **事件嵌套/预算/生命周期**——深度 16、回调 256、弱引用身份去重、owner thread、dispose 和中断快照。
4. **GameSession**——会话对象、active/closed、幂等关闭、两阶段替换；不要顺带改 UI 流程，除非已有明确入口和获批范围。
5. **Action 基础模型**——请求、定义、动态成本、构造不变量、冻结注册表、前置条件、检定配置、效果、预览和结果。
6. **只读解析器**——前置条件、成本修正、AbilityValues 到 CheckService 参数、效果分支。
7. **预验证与原子应用器**——同一 Snapshot 派生每个可能分支的临时状态，任一分支非法时在掷骰前拒绝。
8. **ActionCoordinator**——执行、预览、requestId 幂等、发布/诊断时序、owner thread 和禁止重入。
9. **FinalDecisionService**——先设计受保护的 StoryState 转换，再实现单次锁定和五项 C 条件。
10. **集成回归**——补齐原规格测试及 v1.1 测试。

每个阶段必须单独汇报变更文件、测试命令、测试结果和未解决问题。不得因后续阶段需要而提前实现未批准的剧情内容。

## 11. Codex 工作区保护与执行边界

本文件是设计依据，不是立即修改源码的授权。开始任何实施任务前必须：

1. 执行 `git status --short`，完整报告已修改、删除和未跟踪文件。
2. 不覆盖、不删除、不回滚任何既有用户修改或未跟踪文件。
3. 禁止 `git reset`、`git clean`、`git checkout`、`git restore`。
4. 禁止 `git add .`。
5. 未经明确授权，不修改 Gradle、Wrapper、JDK 版本或构建配置。
6. 未经明确授权，不提交、不推送。
7. 一次只实施一个阶段；若工作区现状与本规格不符，先停止并报告。
8. 每阶段运行相关测试；在获批范围内运行 `gradlew :core:test`、`gradlew build` 和 `git diff --check`。
9. 不得宣称未实际执行的测试或构建已通过。
10. 最新完整实现规则以 Technical Spec v1.1 为准。

## 12. 待后续确认事项

D-03 至 D-17 的核心设计已收敛并整合至 Technical Spec v1.1。实现前仍须注意：

- `StoryState` 现有构造器、Snapshot/restore、Flag 和线索方法签名必须从源码核对；不得臆造。
- `AbilityValues` 的归属、不可变性和读取路径已经确定，但 `GAME_DESIGN.md` 尚未定义正式合法上限；现有 `CheckService` 只要求 `>=1`。范围确认前不得实现完整范围校验。
- `FinalDecisionService` 已确定必须阻止覆盖和重置，但当前 `StoryState.setConflictResolution()` 仍可直接覆盖；实现前必须设计受保护的转换 API 或收窄 setter。
- 当前只有 `Gdx.app.log` 的调用点，没有统一核心日志抽象；规则/事件层首版采用 `java.util.logging`，后续由应用层适配。
- `GameSession` 会话语义已确定，但接入 `MainGame`/Screen 生命周期的具体入口应在实现阶段另行设计，不得未经授权重构 UI。
- `ARCHITECTURE.md` 的相关冲突章节已在本次统一修订中同步。

---

**给 Codex 的核心约束：先读原技术规格、差异审查报告和本补充规格，再核对当前源码。设计文档是目标合同，当前源码是 API 事实。不得把示例剧情数据当成正式内容，不得猜测现有方法签名，不得越过工作区保护规则。**
