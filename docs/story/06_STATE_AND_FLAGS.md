# 06_STATE_AND_FLAGS.md

# 统一状态与标记清单

- **文档状态：** 2026-10-13 建立（设计一致性修订）；2026-10-17 补全状态定义、读取点与一次性标记
- **职责：** 统一登记第一章使用的状态变量与标记，列明含义、写入条件、读取位置、一次性规则与结局影响。
- **唯一来源声明：** 状态与标记的**命名**以本文件为准，其他文档引用时必须与本表一致。
  本文件只登记已批准设计中已经出现的名称，**不新增未经确认的标记**。
- **上游依据：** `STORY_DESIGN.md` 5.2/7.2/7.3/8.4、`COMBAT_RULES.md` 6.3/7.3/8、`ARCHITECTURE.md` 7.3/10.2

---

## 一、状态变量

本文件是状态变量的唯一登记源：初值、范围、增减条件、读取位置与效果均在此定义；
其他文档只描述系统行为并引用本表，不重复写数值。

| 变量 | 初值 | 范围 | 读取位置 |
|---|--:|---|---|
| `time_remaining` | 12 | 0–12 | 行动可用性、`EVT_TIME_ZERO_01`、结局叙述 |
| `risk_level` | 0 | 0–3 | S09 谈判 DC、结局叙述 |
| `enemy_alert` | 0 | 0–3 | S09 谈判 DC、S09 绕行时间成本 |
| `npc_trust_mare` | 0 | 0–3 | S09 谈判 DC |
| `seal_integrity` | 100 | 0–100 | 结局 C 条件、A/B 分档与叙述；写入只来自台账 |
| `clue_flags` | 空集合 | — | 谈判线索计数、战斗效果、结局 C 标记 |
| `prepared_flags` | 空集合 | — | 结局 C、结局 A/B 后果分档、战斗效果 |
| `conflict_resolution` | `UNDECIDED` | 枚举 | 结局判定 |

### 1.1 `time_remaining`

- 初值 12，范围 0–12，不得为负，不得超过初值。
- 减少：按 `STORY_DESIGN.md` 6 的行动成本与 `GAME_DESIGN.md` 4.2 的默认成本扣除；
  战斗结束后的时间代价按 `STORY_DESIGN.md` 7.4 结算。
- 增加：当前没有已定义的恢复来源。
- 读取：行动成本校验、`EVT_TIME_ZERO_01` 触发、结局 A/B 的后果叙述。
- 效果：决定哪些可选行动开放；不决定章节能否结束。

### 1.2 `risk_level`

- 初值 0，范围 0–3，不得为负。
- 增加（每项每章最多一次，+1）：
  1. 首次选择 S06「直接进入」（文档标注「风险较高」）；
  2. S06「搜索安全路线」检定失败（`STORY_DESIGN.md` 6/S06）；
  3. D1 灰雾暴露处置失当（`DEVICE_STATE_LEDGER.md`，映射待确认）；
  4. `EVT_TIME_ZERO_01`。
- 减少：无已定义来源。
- 读取：S09 谈判 DC（每级 +1，见 `STORY_DESIGN.md` 6/S09）；结局 A/B 的后果叙述。
- 效果：提高谈判难度、加重结局叙述；不直接结束游戏。

### 1.3 `enemy_alert`

- 初值 0，范围 0–3。
- 增加：每个战斗实例以 `DEFEAT`、`RETREAT` 或 `SURRENDER` 结束时 +1（每次实例最多一次，上限 3）。
- 减少：无已定义来源。
- 读取：S09 谈判 DC（每级 +1）；S09 绕行时间成本（`enemy_alert >= 2` 时 +1）。
- 效果：使谈判与绕行更困难；不关闭战斗选项。

### 1.4 `npc_trust_mare`

- 初值 0，范围 0–3。
- 增加（每项每章最多一次，+1）：`C03` 进入 `understood`；`C06` 进入 `understood`；
  `counterweight_prepared` 变为 true。
- 减少：当前没有已定义来源。若后续加入威胁或欺骗行动，必须同时定义 −1 条件与读取位置。
- 读取：S09 谈判 DC（每级 −1）。
- 效果：只影响谈判，不直接改变战斗数值。

### 1.5 装置完整度相关变量

- `seal_integrity`：**剧情永久值**。初值 100，范围 0–100；只由
  `docs/story/DEVICE_STATE_LEDGER.md` 的 D1–D6 写入；读取于结局 C 条件与 A/B 分档；
  存档持久，新游戏重置。战斗逻辑不得直接修改该值。
- `seal_integrity_baseline`：**战斗局部快照**。战斗开始时从 `seal_integrity` 复制，只读；
  用于初始化战斗内当前值；战斗结束丢弃，不属于剧情状态。
- `battle_seal_integrity`：**战斗局部当前值**。初始化为 `seal_integrity_baseline`；
  由装置攻击、`DEVICE_GUARD`、`DEVICE_STABILIZE` 等战斗效果读写；只被战斗逻辑读取；
  战斗结束丢弃，不属于剧情状态，不参与结局判定。

三者的规则来源：`COMBAT_RULES.md` 7.3（战斗局部量）与
`docs/story/DEVICE_STATE_LEDGER.md`（剧情永久值）。

### 1.6 `clue_flags` 与 `prepared_flags`

- `clue_flags`：写入者为 `docs/story/04_CLUE_LEDGER.md` 登记的各线索获取/理解事件；
  读取位置为 S09 谈判的关键线索计数（`C03`、`C06`、`C07`、`C08`）、战斗效果与结局 C 标记。
- `prepared_flags`：写入者为 S08 的准备行动与 S10「启动紧急疏散」；
  读取位置为结局 C、结局 A/B 的后果分档与战斗中的装置操作选项。
- 已定义的 `prepared_flags` 成员：`PREP_EVACUATION_STARTED`（S10 救援行动成功）。
  其他 S08 准备成员的 ID 待定。
- 两者在新游戏时重置为空集合。

### 1.7 `conflict_resolution`

- 初值 `UNDECIDED`；取值：`UNDECIDED` / `BLOCKADE` / `EVACUATION` / `RECONSTRUCTION`。
- **进入 S10：** 必须为 `UNDECIDED`。救援行动只写 `PREP_EVACUATION_STARTED`，不写本值。
- **写入：** 玩家在 S10 **确认**最终选择时，同一事务内校验 C 条件（仅 C）→ 计算 A/B 分档
  （如需）→ 写入一次 → 锁定。`RECONSTRUCTION` 仅在五项条件全部满足时可写入。
- **读取：** S11 结局判定（`STORY_DESIGN.md` 8.4）；写入后不再重算进入条件，
  A/B 使用写入时锁定的分档。
- **重复点击/返回：** 写入后拒绝再次写入，不能返回 S10 改写；未确认时取消选择可返回 S10 选项界面。
- **读档：** `UNDECIDED` → 可重新选择（救援标记与已花时间保留）；非 `UNDECIDED` →
  恢复对应结局，不重复结算或扣时间。
- **重置：** 新游戏 → `UNDECIDED`。
- **`UNDECIDED` 保底：** 仅用于 S11 的状态异常恢复（记录错误并按 A 保底），不是正常流程。

## 二、标记清单

| 标记 | 含义 | 写入条件 | 读取位置 | 一次性 | 重置 |
|---|---|---|---|---|---|
| `pressure_system_understood` | 已理解双通道压力系统 | 待确认（对应 `C06` 的 `understood`） | S10 第三路线可用性、结局 C | 是 | 新游戏 |
| `bypass_confirmed` | 已找到并确认废弃旁路 | 待确认（对应 `C07` 的 `understood`） | S10 第三路线可用性、结局 C | 是 | 新游戏 |
| `counterweight_prepared` | 已完成配重机构的实际准备 | S08「实际调整配重」成功（同时按 D4 扣减） | S10 第三路线可用性、结局 C | 是 | 新游戏 |
| `control_access_obtained` | 已取得控制台操作权 | S09 任一方式成功 | S10 第三路线可用性、结局 C | 是 | 新游戏 |
| `guard_weakness_known` | 已知守卫的压力阀弱点 | 待确认 | 战斗（特定组合额外效果） | 否 | 新游戏 |
| `maintenance_route_found` | 已发现可用的备用通道 | S06「搜索安全路线」检定成功（2026-10-17 新增设计） | S09 绕行可用性；战斗（绕过/降低风险） | 否 | 新游戏 |
| `s06_safe_route_closed` | S06「搜索安全路线」已失败关闭 | S06 该检定失败 | S06 选项可用性 | 是 | 新游戏 |
| `counterweight_wrench` | 已取得艾德里克的配重扳手 | **待确认：`STORY_DESIGN.md` 未定义获取方式** | 战斗（一次性「拆卸」） | 是（一场战斗一次） | 新游戏 |
| `felt_vibration` | 已感受地下余振 | **待确认：`STORY_DESIGN.md` 未定义获取方式** | 战斗（蓄力意图提前显示） | 待确认 | 新游戏 |
| `pressure_system_critical` | 剧情永久装置临界标记（**暂未启用**） | 无（战斗内归零不写入；待未来明确剧情事件） | 无（不得加入结局条件） | 待定义 | 新游戏 |
| `d6_settled` | S09 最终战斗的 D6 已结算 | D6 结算事务 | D6 结算前的防重校验 | 是 | 新游戏 |
| `time_zero_processed` | `EVT_TIME_ZERO_01` 已触发 | 时间首次归零 | 事件防重校验 | 是 | 新游戏 |
| `s09_negotiation_closed` | S09 谈判选项已失败关闭 | 谈判检定失败 | S09 选项可用性 | 是 | 新游戏 |
| `s09_bypass_closed` | S09 绕行选项已失败关闭 | 绕行失败（D3 结算） | S09 选项可用性 | 是 | 新游戏 |

说明：

- `maintenance_route_found` 由 S06「搜索安全路线」成功写入；该检定失败时
  `s06_safe_route_closed = true`，S09 绕行不可用，但谈判与战斗仍可用。
- `counterweight_wrench` 与 `felt_vibration` 目前只在 `COMBAT_RULES.md` 8 出现，`STORY_DESIGN.md`
  没有定义获取路径；补齐前实现不得自行编造。
- `battle_seal_integrity` 归零只钳制到 0，不写入 `pressure_system_critical`；该标记暂未启用。
- `playerIncapacitated` 是战斗结果的一次性交还字段（仅用于剧情过渡），不是持久状态或标记，
  因此不登记在本表。
- 所有标记的拼写以本表为准。

## 三、结局判定读取的标记

结局条件的唯一来源是 `STORY_DESIGN.md` 8.4；本表只登记读取关系，不重复定义条件。

读取时机与写入顺序以 `STORY_DESIGN.md` 8.4 为准：C 条件在写入枚举前校验；
A/B 分档在写入事务内计算并锁定。

| 结局 | 读取的状态/标记 |
|---|---|
| A（`BLOCKADE`） | `conflict_resolution`；`seal_integrity` 与 `prepared_flags.PREP_EVACUATION_STARTED` 决定后果分档；`time_remaining`/`risk_level` 仅用于叙述 |
| B（`EVACUATION`） | `conflict_resolution`；同上 |
| C（`RECONSTRUCTION`） | `conflict_resolution`、`pressure_system_understood`、`bypass_confirmed`、`counterweight_prepared`、`control_access_obtained`、`seal_integrity`（剧情侧永久值） |

A/B 不设线索门槛；C 的 `MINIMUM_OPERATIONAL_INTEGRITY` 数值只在 `DEVICE_STATE_LEDGER.md` 定义。

## 四、事件 ID、命名与防重

### 4.1 事件 ID

| 事件 ID | 触发 | 一次性标记 | 写入者 | 读取者 | 重置 |
|---|---|---|---|---|---|
| `EVT_TIME_ZERO_01` | `time_remaining` 首次降至 0 | `time_zero_processed` | 时间结算 | 事件防重校验、`risk_level` 结算 | 新游戏 |

D6 使用 `d6_settled` 标记做防重，不另设事件 ID。

### 4.2 约定

- 状态与标记统一使用小写 `snake_case`，与本表一致。
- 防重不得依赖某个 Screen 是否存在，必须由可验证的状态判定（`ARCHITECTURE.md` 7.3、`DEVELOPMENT_RULES.md` 6.4）。
- 本表中「写入条件」为「待确认」的项，表示设计文档尚未定义触发条件，**实现前必须补齐**。
- 读档不得重置一次性标记；只有新游戏才重置。

## 五、待确认问题

1. 第二节中仍标为「待确认」的字段（`pressure_system_critical` 已裁定为暂未启用，不再属于待确认）。
2. `counterweight_wrench`、`felt_vibration` 的获取路径。
3. 「理解」（`understood`）与「验证」（`verified`）状态的具体触发条件未定义。
4. 隐藏事件中除 `EVT_TIME_ZERO_01` 外的阈值与后果未定义。
5. S09 谈判 DC 公式（基础 12、修正项、8–16 夹取）为原型值，待试玩调整。
6. A/B 后果分档权重（`device_ok` 与 `rescue_done` 各 +1）为原型，待试玩验证。
7. S06 成功 → `maintenance_route_found`、绕行机械 DC 12、S10 救援成本 1 是 2026-10-17
   新增设计，待复核与试玩。
8. 表外战斗结果必须先登记，不得自动套用 D6。

## 六、变更记录

| 日期 | 变更 |
|---|---|
| 2026-10-13 | 建立统一清单；汇总 `STORY_DESIGN.md` 7.2/8.4 与 `COMBAT_RULES.md` 7.3/8 已出现的状态与标记；标出未定义项 |
| 2026-10-17 | 补全 `risk_level`/`enemy_alert`/`npc_trust_mare` 的初值、范围、增减与读取点；新增 `d6_settled`、`time_zero_processed`、`s09_negotiation_closed`、`s09_bypass_closed`；登记 `EVT_TIME_ZERO_01`；结局条件改为引用 `STORY_DESIGN.md` 8.4 |
| 2026-10-17（第二轮） | 补齐 `maintenance_route_found` 的写入与 `s06_safe_route_closed`；`pressure_system_critical` 改为暂未启用；同步异常战斗结果与 D2/D3 |
| 2026-10-17（第三轮） | 复核异常结果：`enemy_alert` 的 +1 来源加入 `SURRENDER`；说明 `playerIncapacitated` 为一次性交还字段而非持久标记 |
| 2026-10-17（第四轮） | 登记 `PREP_EVACUATION_STARTED`；`prepared_flags` 读取位置加入结局 A/B 后果分档 |
| 2026-10-17（第五轮） | 分离 `seal_integrity` / `seal_integrity_baseline` / `battle_seal_integrity`；补全 `conflict_resolution` 的进入、写入、锁定与读档生命周期 |
