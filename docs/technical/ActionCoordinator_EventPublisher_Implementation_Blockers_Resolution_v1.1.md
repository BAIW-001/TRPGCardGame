# ActionCoordinator / EventPublisher 补充规格：实现阻塞项收敛

> 版本：1.1
> 日期：2026-12-19
> 状态：设计补充；进入编码前的约束文件
> 配套文件：
> - `ActionCoordinator_EventPublisher_Technical_Spec.md`
> - `ActionCoordinator_EventPublisher_Architecture_Decisions_Addendum.md`
> - `IMPLEMENTATION_GAP_REVIEW.md`
>
> 本文件用于补齐 v1.0 补充规格在只读一致性审查中暴露的实现阻塞项。本文明确的决策优先于前述文档中相应的未明确表述。未涉及部分继续遵循原技术规格。本文不授权直接修改 Java 源码、原有 Markdown、Gradle 或 Git 历史。

---

## 1. 收敛摘要

| 编号 | 问题 | 本版决策 |
|---|---|---|
| P0-1 | 属性值不在 StoryState | 新增不可变 `AbilityValues`，由 `GameSession` 持有并注入 Action 检定解析链 |
| P0-2 | 动态时间成本无数据模型 | `ActionDefinition` 增加条件成本修正规则；所有命中修正累加 |
| P1-1 | 线索状态无等级顺序 | 改为状态集合包含判断与添加；不建立线性等级 |
| P1-2 | 通用效果可覆盖最终结局 | 通用 ActionEffect 禁止修改 `conflictResolution`；结局使用独立受保护入口 |
| P2 | PreparedFlag 只能添加 | 效果命名为 `MarkPreparedFlag`，只增不减 |
| P1 | 效果越界失败语义不明 | 所有效果分支在掷骰前预验证；非法分支作为定义/配置错误在掷骰前拒绝 |
| P1 | 时间归零交接不明 | `ActionResult` 携带归零信号；协调器不处理剧情；执行期间禁止行动重入 |
| P2 | DiagnosticSink 异常语义不明 | sink 异常不改变已完成行动结果；通过独立故障处理器报告；相同 requestId 不重复调用 sink |
| P2 | GameSession 关闭/替换不明 | 会话关闭幂等；关闭先失效协调器再 dispose publisher；新会话构建成功后才替换旧会话 |
| P2 | ActionDefinition 不变量不完整 | 固定检定/无检定互斥、列表非空规则、隐藏信息字段和注册表冻结方式 |
| P2 | 差异报告过时 | 标记为 v1.0 发布前的历史快照，不再作为当前决策状态 |

---

## 2. P0-1：角色属性值归属

### 2.1 决策

**不扩展现有 `StoryState`。新增独立、不可变的 `AbilityValues`，由 `GameSession` 持有。**

理由：

- 当前 `StoryState` 表达章节和剧情进程状态；将角色基础能力值塞入其中会混合角色构建数据与剧情状态。
- v1.0 已明确不改变现有 `StoryState` 字段定义。
- `AbilityValues` 是小型不可变值对象，不需要拥有独立的复杂生命周期或事件系统。
- 属性值可随存档持久化，但不应被普通剧情效果随意修改。

建议结构：

```text
GameSession
 ├── StoryState
 ├── AbilityValues
 ├── ActionCoordinator
 └── EventPublisher
```

### 2.2 AbilityValues 约束

首版包含四项属性，与现有 `Ability` 一一对应：

- PERCEPTION（察觉）
- PERSUASION（交涉）
- KNOWLEDGE（学识）
- MECHANICAL（机械）

实际枚举名称必须以当前源码为准；上列是语义对照，不授权擅自重命名现有 `Ability`。

要求：

1. `AbilityValues` 不可变。
2. 构造时必须提供四项属性值。
3. 属性值合法范围必须与 `GAME_DESIGN.md` 中正式角色属性规则一致；实现前核对该文档和现有项目配置，不得自行猜测范围。
4. 提供按 `Ability` 查询属性值的只读方法。
5. 不提供普通 ActionEffect 修改属性值的能力。
6. 新游戏从角色初始配置构造；读档从存档数据恢复。
7. `GameSession` 持有唯一 `AbilityValues` 引用，并将同一对象注入 `CheckResolver` 或 `ActionCoordinator`。
8. 存档必须保存属性值；恢复时验证四项齐全且均合法。

`CheckResolver` 的属性值来源改为 `AbilityValues`，不再要求从 `StoryState` 读取。`StoryState` 仍作为检定中其他动态状态和前置条件的数据来源。

### 2.3 对原规格的修订

原补充规格 §4.3 的 `attributeValueSource` 应解释为从会话角色数据 `AbilityValues` 读取，而不是从 `StoryState` 读取。

建议检定定义直接包含 `Ability`，由 `CheckResolver` 执行：

```text
attributeValue = abilityValues.getValue(checkDefinition.ability)
CheckService.roll(ability, attributeValue, dc, bonus)
```

禁止 UI 在执行行动时传入任意属性值；禁止 Action 层复制 D20 公式。

---

## 3. P0-2：动态时间成本模型

### 3.1 决策

`ActionDefinition` 除 `baseTimeCost` 外，增加不可变的 `costModifiers` 列表。

每条修正规则包含：

- 一个 `ActionPrecondition` 条件；
- 一个整数 `delta`，表示成本增量，可正可负。

示意：

```text
baseTimeCost = 1

costModifiers:
  - condition: EnemyAlertAtLeast(2)
    delta: +1
```

当 `enemyAlert >= 2` 时，最终成本为 2；否则为 1。

### 3.2 计算规则

1. 先读取 `baseTimeCost`。
2. 按定义顺序评估全部成本修正规则。
3. 每条条件满足时，将其 `delta` 加入总成本。
4. 所有命中修正累加，不采用“只取第一条”或“优先级覆盖”。
5. 使用溢出安全的整数运算。
6. 最终成本小于 0 时，属于非法行动定义/配置，必须在执行副作用发生前拒绝。
7. 最终成本等于 0 合法。
8. 成本解析只读，不修改 StoryState。
9. `preview()` 和 `execute()` 使用同一解析逻辑；execute 必须重新计算。
10. 修正规则中的条件不得通过隐藏错误消息泄露给玩家。

`ActionCostResolver` 只负责解析成本，不支付时间。时间支付仍由 `ActionEffectApplier` 与现有 `TimeManager` 协作完成。

### 3.3 与前置条件的区别

成本修正规则不等同于行动前置条件：

- 前置条件不满足：行动禁止执行。
- 成本修正规则不满足：该条修正不生效，行动仍可继续。
- 多条成本修正规则互相独立，所有满足的修正均生效。

如某个剧情条件的含义是“不能执行”，必须放入 `preconditions`，不能用极高成本模拟禁止。

---

## 4. P1-1：线索状态采用集合语义

### 4.1 决策

**不为 `ClueStatus` 建立线性等级或全序。**

`FOUND` 是其他状态的必要前置条件，但 `UNDERSTOOD`、`VERIFIED`、`USED` 彼此独立。允许例如：

```text
FOUND + USED
FOUND + VERIFIED
FOUND + UNDERSTOOD + USED
```

### 4.2 前置条件语义

线索前置条件定义为：

```text
HasClueStatus(clueId, requiredStatus)
```

判断规则：该线索当前状态集合是否包含 `requiredStatus`。

不得使用 `>=`、ordinal 比较或状态等级排序。

### 4.3 效果语义

线索效果定义为：

```text
AddClueStatus(clueId, status)
```

规则：

1. `FOUND` 可通过获取线索建立。
2. 添加 `UNDERSTOOD`、`VERIFIED`、`USED` 前，必须已存在 `FOUND`。
3. 添加状态只增加对应成员，不删除其他成员。
4. 重复添加同一状态为幂等操作。
5. 重复获取线索不得重置或降低已有状态。
6. 不从线索状态自动推导 StoryFlag。
7. 实现必须复用当前 `StoryState` 的线索 API，不维护第二份线索数据。

---

## 5. P1-2：conflictResolution 受保护

### 5.1 决策

**首版通用 `ActionEffect` 不得包含设置 `conflictResolution` 的效果。**

禁止把 `conflictResolution` 作为普通数值/枚举 setter 交给通用 `ActionEffectApplier` 任意修改。这样可避免普通行动通过新的 `requestId` 覆盖已经确认的结局。

### 5.2 最终选择专用入口

结局选择应由独立的专用应用服务处理，例如：

```text
FinalDecisionService
 ├── 验证当前 conflictResolution == UNDECIDED
 ├── 验证指定结局的专属条件
 ├── 验证 RECONSTRUCTION 所需的五项条件
 └── 调用 StoryState 受保护的最终选择转换 API
```

具体五项条件必须从当前 `STORY_DESIGN.md` 的正式规则读取，不能根据摘要或示例猜测。

### 5.3 锁定规则

1. 只有当前值为 `UNDECIDED` 时允许首次写入最终选择。
2. 写入任意最终结局后锁定。
3. 禁止改成另一个最终结局。
4. 禁止改回 `UNDECIDED`。
5. `RECONSTRUCTION` 条件不满足时拒绝写入。
6. 结局入口必须有独立测试覆盖首次选择、重复选择、覆盖选择、重置和条件不足。
7. `StoryState` 当前公开 setter 若仍可任意覆盖，必须在实现最终选择服务前增加受保护的领域 API，并评估是否需要降低原 setter 可见性。不得让通用 Action 效果调用旧 setter 绕过保护。

本版不把结局选择并入通用 ActionEffect 事务。若未来需要将结局选择与行动时间、其他效果合并为一个事务，必须另行设计并批准专用事务边界。

---

## 6. P2：PreparedFlag 效果只增不减

效果类型名称固定为 `MarkPreparedFlag`，不使用含糊的 `SetPreparedFlag(flag, boolean)`。

规则：

- 只能添加准备标记。
- 重复添加为幂等操作。
- 首版不提供移除或设置 false 的 ActionEffect。
- 使用现有 `StoryState.markPrepared()` API。
- 如果未来需要撤销准备标记，应作为单独规则变更，不得在当前效果类中预留未实现的 false 分支。

---

## 7. P1：效果越界与掷骰顺序

### 7.1 决策

**任何可预见的效果应用失败，必须在掷骰前发现。**

当前 ActionEffect 是静态、明确的状态操作；数值范围、线索状态前置条件等都可以在检定前基于当前状态验证。因此执行顺序修订为：

1. 校验请求、行动定义和前置条件。
2. 解析动态时间成本并验证非负、无溢出。
3. 检查时间是否足够。
4. 解析本次行动可能采用的效果分支。
5. 在临时 StoryState 上预验证将要支付成本及所有可能检定结果分支的效果。
6. 若任何分支违反状态约束，作为配置/规则定义错误在掷骰前拒绝；不得消费骰点。
7. 只有预验证通过后才进行 D20 检定（若需要）。
8. 选择实际分支，在临时状态上应用时间成本与对应效果。
9. 原子提交。
10. 生成并缓存 ActionResult。
11. 发布事件并处理诊断。
12. 返回结果。

### 7.2 预验证要求

有检定行动必须分别验证成功效果和失败效果；不能只验证最终随机选中的分支，因为另一分支可能长期潜伏非法配置。

无检定行动只验证 `noCheckEffects`。

预验证不得改变原始 `StoryState`，不得掷骰，不得发布事件。

### 7.3 错误分类

- 定义构造时即可发现的错误（null、非法 DC、负成本基础值、非法字段组合等）：构造时抛出参数/配置异常。
- 依赖当前状态才能发现的非法效果（例如风险已经为 3，效果还要求 +1）：执行前预验证失败，作为行动定义与当前状态不兼容的规则配置错误报告；不得伪装成玩家检定失败。
- 程序缺陷或不可预期异常：传播异常，不得转换成 `EXECUTION_ERROR` 掩盖。
- 只有未来明确列为可预期游戏分支的失败，才可以设计成普通 ActionResult 状态，并且必须定义 requestId 缓存行为。

由于首版预验证在掷骰前完成，正常流程不会出现“已掷骰但效果越界失败”。若提交阶段仍发生异常，应视为程序/并发/状态完整性错误，异常传播且原始状态不变。

### 7.4 幂等性

`requestId` 缓存规则继续沿用原规格：

- 正常生成 ActionResult 后先缓存，再发布事件。
- 同 requestId 重复调用返回第一次缓存的 ActionResult。
- 不再次掷骰、不再次扣时、不再次发布 ActionCompletedEvent。
- 预验证异常发生在 ActionResult 生成前，不缓存结果；但由于异常必须在掷骰前发生，不存在已消费骰点后重试重掷的问题。

---

## 8. P1：时间归零交接和事件顺序

### 8.1 ActionResult 携带时间结果

`ActionResult` 必须保留本次时间支付结果中的归零信号，建议包含：

- `timeSpent`
- `timeRemainingAfterAction`
- `timeZeroTriggered`

若现有 `TimeSpendResult` 是不可变对象且不包含不必要的内部状态，可直接在 `ActionResult` 中保留该结果；否则映射为以上明确字段。

`timeZeroTriggered` 表示本次成功支付成本时，时间从正数首次降至 0。它不等同于“归零剧情已处理”。

### 8.2 职责归属

- `TimeManager`：评估成本和归零转换。
- `ActionEffectApplier`：原子提交时间变化。
- `ActionCoordinator`：把归零信号放入 ActionResult，不处理剧情。
- 章节流程控制器：读取 ActionResult 的归零信号，执行归零剧情处理，并设置 `time_zero_processed`。
- `StoryState`：保存 `time_zero_processed`，不自行触发章节跳转。

### 8.3 发布顺序和禁止重入

为避免事件监听器在归零剧情尚未处理时发起下一次行动，首版采用以下规则：

1. `ActionCoordinator.execute()` 进入执行时设置 `executing` 标志。
2. 行动提交后发布 `ActionCompletedEvent`。
3. 在事件发布和诊断交接期间，任何监听器重入同一个 `ActionCoordinator.execute()` 或 `preview()` 均抛出 `IllegalStateException`。
4. 事件监听器可以读取已提交状态，但不能在当前行动尚未返回前执行下一行动。
5. `execute()` 返回包含 `timeZeroTriggered` 的 ActionResult。
6. 章节流程控制器收到结果后，负责调用归零剧情处理器，并设置 `time_zero_processed`。
7. 归零处理完成后，流程控制器才允许下一次玩家行动。

此规则不禁止 EventPublisher 自身按原规格支持嵌套事件发布；它只禁止通过当前 ActionCoordinator 在一次行动尚未结束时重入执行另一行动。

### 8.4 缓存和重复请求

ActionResult 在发布 ActionCompletedEvent 前缓存。重复 requestId 返回同一结果，不重新触发事件。

章节流程控制器处理 `timeZeroTriggered` 时，必须同时检查 `time_zero_processed`，保证流程处理幂等。不能依赖 ActionCoordinator 重复发布事件来补做归零处理。

---

## 9. P2：EventDiagnosticSink 失败策略

### 9.1 决策

**EventDiagnosticSink 的普通异常不得改变行动执行结果，也不得让调用方收到“行动失败”的表象。**

执行顺序：

1. Action 状态提交成功。
2. 创建 ActionResult 并放入 requestId 缓存。
3. 发布 ActionCompletedEvent，获得 EventPublishResult。
4. 将 EventPublishResult 交给 EventDiagnosticSink。
5. 若 sink 正常，继续返回已缓存 ActionResult。
6. 若 sink 抛出 `Exception`，捕获该异常并交给独立的 `DiagnosticSinkFailureHandler`。
7. 无论 sink 正常或异常，行动结果仍为已完成的 ActionResult；不得回滚。

建议故障处理接口：

```java
public interface DiagnosticSinkFailureHandler {
    void onFailure(Exception exception);
}
```

默认实现应使用项目已有日志设施；若项目尚无日志设施，可采用 `java.util.logging`，不得为此擅自新增外部依赖或修改 Gradle。

故障处理器自身抛出普通 `Exception` 时，使用最后保障的标准错误日志记录；不得改变行动结果。`Error` 不捕获，按原规格传播。

### 9.2 重试行为

- 相同 requestId 命中缓存：直接返回缓存 ActionResult。
- 不重复发布事件。
- 不重复调用 EventDiagnosticSink。
- sink 失败不触发自动重试。
- 诊断数据如需可靠持久化，属于后续日志/遥测设计，不属于首版 ActionCoordinator。

这样可以避免同一行动已完成、调用方却因诊断 sink 异常收到执行失败的矛盾。

---

## 10. P2：GameSession 关闭与替换

### 10.1 GameSession 生命周期

`GameSession` 增加明确的 active/closed 生命周期。

建议公开职责：

- `isClosed()`：查询会话是否已关闭。
- `close()` / `dispose()`：结束会话并释放会话级资源。

关闭规则：

1. `close()` 必须在 owner thread 调用。
2. 第一次关闭时先将会话标记为 closed。
3. 使 `ActionCoordinator` 失效，后续 `execute()` / `preview()` 抛出 `IllegalStateException`。
4. 调用 `EventPublisher.dispose()` 清理监听器、去重记录和诊断快照。
5. 重复关闭安全、幂等。
6. 关闭后的 `GameSession` 不得重新激活。
7. 不允许把旧会话中的 coordinator 或 publisher 注入新会话。
8. `isClosed()` 可在关闭后查询；其他业务操作不可用。

`ActionCoordinator` 应提供包内或受控的失效入口，不向 UI 暴露任意重置会话缓存的方法。

### 10.2 会话替换

新游戏或读档不得先销毁旧会话再尝试创建新会话。

采用两阶段替换：

1. 在临时变量中完整构建新 GameSession。
2. 新会话构建、存档读取和状态验证全部成功后，才将当前会话引用切换为新会话。
3. 切换完成后关闭旧会话。
4. 若新会话构建或存档读取失败，保留旧会话不变。

### 10.3 行动执行期间禁止替换

会话替换只能发生在当前 ActionCoordinator 没有执行行动、没有发布当前行动完成事件时。

若在事件监听器回调中请求替换会话，应由应用层排队到当前行动调用栈退出后执行；不得在回调栈中直接关闭正在发布事件的会话。

`GameSession.close()` 若检测到当前行动仍处于执行/发布阶段，应拒绝关闭并抛出 `IllegalStateException`，而不是在中途破坏事件快照。

---

## 11. P2：ActionDefinition 构造不变量

### 11.1 必需字段

| 字段 | 规则 |
|---|---|
| `actionId` | 非 null、trim 后非空 |
| `baseTimeCost` | >= 0 |
| `costModifiers` | 不可变列表；允许空列表 |
| `preconditions` | 不可变列表；允许空列表 |
| `checkDefinition` | 可选；null 表示无检定 |
| `successEffects` | 不可变列表 |
| `failureEffects` | 不可变列表 |
| `noCheckEffects` | 不可变列表 |
| `checkVisibility` | 检定信息公开策略 |
| `preconditionVisibility` | 前置条件原因公开策略 |

### 11.2 检定与无检定互斥

有检定行动：

- `checkDefinition != null`
- `noCheckEffects` 必须为空
- `successEffects` 和 `failureEffects` 可以为空

无检定行动：

- `checkDefinition == null`
- `successEffects` 必须为空
- `failureEffects` 必须为空
- 使用 `noCheckEffects`，允许为空

三个效果列表不得同时承担多个分支的隐式默认值。

### 11.3 空效果列表

空效果列表合法。它表示该分支只支付时间，不产生额外 StoryState 效果。

不得要求每个行动都必须修改至少一个 Flag 或数值。

### 11.4 隐藏信息字段

首版至少支持：

- `isCheckInfoPublic`：是否向玩家公开检定 DC 等信息。
- `isPreconditionFailureReasonPublic`：是否公开前置条件失败的具体原因。

若单条前置条件需要不同公开策略，可在 `ActionPrecondition` 上增加自身可见性元数据；整体字段与单条字段冲突时，按更严格的隐藏策略处理。

内部诊断可以保留完整失败原因，但 UI 只能拿到经过过滤的 `ActionPreview` 展示信息。

### 11.5 ActionRegistry 冻结

首版采用构造时注册：

1. 创建 Registry 时接收完整定义集合。
2. 验证每个定义非 null。
3. 验证 actionId 唯一。
4. 完成后内部集合不可变。
5. 不提供运行时 register/unregister。
6. 不使用 builder 的半成品状态对外暴露。
7. 重复 actionId 在 Registry 构造时抛配置异常。

---

## 12. D-04 其他模型措辞修订

### 12.1 AbilityValues 与 GameSession

更新 `GameSession` 结构为：

```text
GameSession
 ├── StoryState
 ├── AbilityValues
 ├── ActionCoordinator
 └── EventPublisher
```

`ActionCoordinator` 依赖 `StoryState`、`AbilityValues`、规则解析器、事件发布器和诊断接口。若采用构造器注入，应保证所有依赖都来自同一个 GameSession。

### 12.2 ActionPrecondition

允许的条件仍为明确类型，不允许任意 Lambda、脚本字符串或反射表达式。

线索条件采用集合包含语义，不存在状态等级比较。

### 12.3 ActionEffect

通用效果首版包括：

- 设置/清除普通 StoryFlag（以现有 `setFlag` 语义为准）。
- `MarkPreparedFlag`（只增不减）。
- 获取线索、添加线索状态。
- 风险、警戒、NPC 信任、封印完整度的严格数值调整。
- **不包括** `conflictResolution` 修改。
- **不包括**角色基础属性值修改。

---

## 13. 修订后的行动执行顺序

```text
execute(request)
  │
  ├─ owner-thread / session-active / not-reentrant 检查
  ├─ requestId 缓存检查
  ├─ ActionRegistry 查找定义
  ├─ 前置条件评估（全量 AND）
  ├─ 动态时间成本解析
  ├─ TimeManager 时间可用性评估
  ├─ 解析成功/失败/无检定效果
  ├─ 预验证所有可能分支（临时状态，不改原状态）
  ├─ 若有检定：CheckResolver + CheckService.roll
  ├─ 选择实际效果分支
  ├─ ActionEffectApplier 原子提交时间与效果
  ├─ 生成 ActionResult（含 timeZeroTriggered）
  ├─ 缓存 requestId → ActionResult
  ├─ 发布 ActionCompletedEvent
  ├─ EventDiagnosticSink 消费 EventPublishResult
  └─ 返回缓存的 ActionResult
```

前置条件失败、时间不足、未知行动均不掷骰、不扣时间、不应用效果。

`execute()` 期间不允许通过同一个 ActionCoordinator 重入另一个行动。重复 requestId 的缓存命中应在执行重入保护之前按明确的实现顺序处理，但不得允许监听器借此触发新的行动副作用；推荐先检查 `executing`，再查缓存，以保证回调期间所有 execute 调用均被拒绝。

---

## 14. IMPLEMENTATION_GAP_REVIEW.md 状态处理

`IMPLEMENTATION_GAP_REVIEW.md` 是补充规格发布前的只读静态审查快照，不是当前设计状态的权威来源。

后续如获批准更新该报告，应在开头增加：

> 本报告记录补充规格发布前的代码差异快照。D-03、D-05、D-06、D-07 的设计决策已由后续补充规格收敛；本报告中的相关“待确认”描述不再代表当前设计状态。代码实现状态仍需通过新的代码审查确认。

状态表：

| 项目 | 设计状态 | 代码状态 |
|---|---|---|
| D-01 旧架构文档同步 | 职责已收敛 | `ARCHITECTURE.md` 尚待单独同步 |
| D-03 GameSession | 已收敛；包含关闭与替换规则 | 尚待实现 |
| D-04 Action 模型 | 本版补齐主要阻塞项 | 尚待实现 |
| D-05 检定失败扣时 | 已收敛 | 尚待实现 |
| D-06 诊断出口 | 已收敛；含 sink 失败策略 | 尚待实现 |
| D-07 owner-thread | 已收敛 | 尚待实现 |

不得把“设计已收敛”表述成“代码已实现”。

---

## 15. 实施前核对清单

Codex 在任何 Java 实施前必须核对：

- [ ] 现有 `Ability` 枚举的真实常量名称。
- [ ] `GAME_DESIGN.md` 四项属性的初始值、合法范围和角色属性规则。
- [ ] `StoryState` 的 Snapshot、restore、线索状态 API 和 Flag API 的真实签名。
- [ ] `STORY_DESIGN.md` 中 `RECONSTRUCTION` 的五项条件原文。
- [ ] 当前 `TimeSpendResult` 的真实字段及归零语义。
- [ ] 项目现有日志设施，避免擅自新增依赖。
- [ ] 当前 Java 版本；不得未经授权使用新语言特性。
- [ ] 当前 MainGame/Screen 生命周期，确定 GameSession 替换入口。
- [ ] 当前工作区 Git 状态，保护全部未提交修改和未跟踪文件。

若任何事实与本文预期不符，先停止对应阶段并报告差异，不得自行猜测 API 或剧情规则。

---

## 16. Codex 工作区保护

本文件不构成实施授权。后续实施任务仍必须遵守：

1. 开始前执行并报告 `git status --short`。
2. 不覆盖、删除、回滚用户已有修改或未跟踪文件。
3. 禁止 `git reset`、`git clean`、`git checkout`、`git restore`。
4. 禁止 `git add .`。
5. 未经授权不修改 Gradle、Wrapper、JDK 版本或构建配置。
6. 未经授权不提交、不推送。
7. 每次只实施一个明确阶段。
8. 每阶段报告变更文件、测试命令、实际结果和未解决问题。
9. 不得声称未实际执行的测试或构建已通过。
10. 不得擅自把示例行动或假想 Flag 写入正式剧情。

**设计原则：当前源码决定 API 事实；技术规格决定目标行为；剧情文档决定正式剧情条件。三者不一致时先报告并停止，不得用猜测填补。**

---

> **后续整合状态（2026-12-19）：** 本文件原始决策内容保持不变；已确认规则已整合进 `ActionCoordinator_EventPublisher_Technical_Spec.md` v1.1 与 `ActionCoordinator_EventPublisher_Architecture_Decisions_Addendum.md` v1.1。`IMPLEMENTATION_GAP_REVIEW.md` 已被标注为补充规格发布前的历史快照。实现前仍存在 `GAME_DESIGN.md` 未定义属性合法上限这一事实缺口；不得把原文件中的语义示例名称替代真实源码枚举或剧情规则。
