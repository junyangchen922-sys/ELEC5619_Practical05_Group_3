# JIRA 看板规划

**ELEC5619 Object-Oriented Application Frameworks — Semester 2**
**项目：** AI-Powered Collaborative Trip Planner
**小组：** ELEC5619_Practical05_Group_3
**看板：** https://uni-team-h8bgpn1k.atlassian.net/jira/software/projects/SCRUM/boards/1

本文档是 `Use-Case-Specification.md` 和 `Requirements-Specification.md` 的配套。那两份覆盖
*用例*，这份覆盖看板上其余需要存在的东西——共享基础设施、被评分的交付物，以及三个 sprint
的排布。

本版按看板实际状态重写。看板与文档在 Sprint 2 出现分岔后，全组决定以看板为准，因此三处
文档决策被反转，均记录在 `Use-Case-Specification.md` §12 决策 6、7、9。

---

## 1. Epic

看板上共 12 个 epic（另有两个重复条目待删，见 §7）。9 个来自 README 的需求名称，
Concurrency 在 Sprint 2 从异常流升格为独立 epic，另外 2 个是因为有些实际工作不属于任何单一
功能。

| Epic | JIRA | 前缀 | 负责人 | 说明 |
| --- | --- | --- | --- | --- |
| Accounts | SCRUM-15 | A | Jialin Zheng | |
| Trips | SCRUM-16 | T | Jialin Zheng | |
| Itinerary | SCRUM-20 | I | Shutong Cai | |
| Map | SCRUM-22 | M | Junyang Chen | |
| Weather | SCRUM-27 | W | Molin Li | |
| **Concurrency** | SCRUM-58 | **C** | Junyang Chen | *Sprint 2 新增*。原为 `UC-I2` E4，现为三个用例 |
| AI Draft | SCRUM-37 | D | Molin Li | |
| AI Review | SCRUM-38 | R | Molin Li | should-have |
| Expenses | SCRUM-87 | E | Yashi Zhu | |
| Budget | SCRUM-82 | B | Yashi Zhu | |
| **Infrastructure** | SCRUM-75 | — | — | 全组依赖的共享工作，对应 README §5「Also responsible for」那一列 |
| **Project Deliverables** | SCRUM-77 | — | — | 被评分的交付物——demo、retrospective、proposal |

Epic 的短名（Accounts、Trips……）是规范标签，需求编号、看板卡片、分支名共用它。看板上部分
epic 带有更长的描述性 summary（例如 `Budget: Trip budget overview`），那是 summary，不是标签。

> JIRA 中文界面对照：Epic = **长篇故事**，Story = **故事**，Task = **任务**。

---

## 2. 为什么需要 Infrastructure 和 Project Deliverables 这两个 Epic

Sprint 1 的评分标准里有一条：**「Evidence of individual contributions (e.g. JIRA updates)」
0.25 分**。而按 sprint 排布，Sprint 1 的用例只有 Accounts、Trips、Itinerary、Weather，
分别属于 Jialin、Shutong、Molin。Junyang 和 Yashi 在 Sprint 1 将没有任何看板记录，尽管他们
做的是全组依赖的工作。

那些工作是真实的，README §5 里本来就写明了。它们只是没有用例形态，因为它们不是「某个 actor
做的事」。给它们一个 epic，可以让工作可见，同时不污染用例模型。

retrospective、demo、contribution log 同理：三者在 Sprint 1 都直接计分，但都不属于任何功能
epic。

> **同样的问题现在出现在 Sprint 2 和 Sprint 3。** 见 §7 的人均分布表——Shutong 在这两个
> sprint 都是 0 条，Jialin 和 Molin 在 Sprint 2 是 0 条。上面这一整节的论证同样适用，只是
> 对象换了人。

---

## 3. Sprint 1 看板（18 Aug – 1 Sep，23 条）

### 3.1 用例类 Story

| JIRA | Story | Epic | 负责人 |
| --- | --- | --- | --- |
| SCRUM-17 | `[UC-A1] Register` | Accounts | Jialin Zheng |
| SCRUM-19 | `[UC-A2] Log In` | Accounts | Jialin Zheng |
| SCRUM-25 | `[UC-T1] Create Trip` | Trips | Jialin Zheng |
| SCRUM-26 | `[UC-T2] Invite Member` | Trips | Jialin Zheng |
| SCRUM-28 | `[UC-T3] View Trip` | Trips | Jialin Zheng |
| SCRUM-29 | `[UC-T4] Join Trip` | Trips | Jialin Zheng |
| SCRUM-108 | `[UC-T5] Remove Member` | Trips | Jialin Zheng |
| SCRUM-21 | `[UC-I1] Add Activity` | Itinerary | Shutong Cai |
| SCRUM-30 | `[UC-I2] Edit Activity` | Itinerary | Shutong Cai |
| SCRUM-48 | `[UC-I3] Reorder Activity` | Itinerary | Shutong Cai |
| SCRUM-63 | `[UC-I4] Delete Activity` | Itinerary | Shutong Cai |
| SCRUM-44 | `[UC-W1] Check Weather` | Weather | Molin Li |

共 12 个。把 `Use-Case-Specification.md` 里对应的验收标准原样粘进每个
story 的 description——评分标准里说的「well-defined tasks with acceptance criteria」指的就是
这个。

> **工作量预警：** Jialin 一个人占了 12 个中的 7 个。Accounts 和 Trips 合起来是整个系统的
> 地基，全部落在同一个 sprint。是否把一个 Trips 用例挪到 Sprint 2，或者安排人协助，值得讨论。

### 3.2 基础设施类 Story

| JIRA | ID | Story | 负责人 |
| --- | --- | --- | --- |
| SCRUM-88 | INFRA-1 | React Application Skeleton and Routing | Junyang Chen |
| SCRUM-89 | INFRA-2 | Shared Components and HTTP Client Encapsulation | Junyang Chen |
| SCRUM-79 | INFRA-3 | API Contract and Naming Conventions | Jialin Zheng |
| SCRUM-81 | INFRA-4 | Security Configuration | Jialin Zheng |
| SCRUM-107 | INFRA-5 | Draft Database Schema（PostgreSQL，含活动表版本列） | Shutong Cai |
| SCRUM-85 | INFRA-6 | External-service calling pattern | Molin Li |
| SCRUM-91 | INFRA-7 | Test conventions and integration test scaffolding | Yashi Zhu |

每个 story 的 Definition of Done 见 `JIRA-卡片内容清单.md` 第二节。

共 7 个。加上这些，五个人在 Sprint 1 都有看板记录。

> **INFRA-5 的 DoD 已修改。** 乐观并发需要活动表上有版本列。原计划把它放在 Sprint 2 的
> INFRA-8，但 INFRA-8 不在看板上，而且 Sprint 2 才加意味着要改动 Sprint 1 已经「评审通过后
> 固化」的表。放进 Sprint 1 初稿是唯一不制造返工的做法。

### 3.3 交付物类 Story

| JIRA | Story | 负责人 | 对应分值 |
| --- | --- | --- | --- |
| SCRUM-92 | `[DELIV] Sprint 1 demo preparation` | Yashi Zhu | 1 分 — live demo |
| SCRUM-93 | `[DELIV] Sprint 1 retrospective` | 全组 | 0.25 分 — retrospective 文档 |
| SCRUM-83 | `[DELIV] Contribution Log` | Jialin Zheng | 0.25 分 — evidence of individual contributions |
| SCRUM-100 | `[DELIV] Use-case diagram` | Junyang Chen | 供 Week 6 的 proposal 使用 |

`[DELIV] Project proposal` 已移至 Sprint 2（SCRUM-94），因为 Week 6 落在 Sprint 2 窗口内。

---

## 4. Sprint 2 看板（1 Sep – 15 Sep，11 条）

### 4.1 用例类 Story

| JIRA | Story | Epic | 负责人 |
| --- | --- | --- | --- |
| SCRUM-31 | `[UC-M1] View Daily Itinerary on Interactive Map` | Map | Junyang Chen |
| SCRUM-45 | `[UC-M2] Search Places and Autocomplete POI` | Map | Junyang Chen |
| SCRUM-52 | `[UC-M3] Geocode and Cache POI Metadata` | Map | Junyang Chen |
| SCRUM-73 | `[UC-C1] Optimistic Concurrency Control for Itinerary Editing` | Concurrency | Junyang Chen |
| SCRUM-74 | `[UC-C2] Conflict Resolution UI` | Concurrency | Junyang Chen |
| SCRUM-76 | `[UC-C3] Real-Time Edit Presence & Notification Badge` | Concurrency | Junyang Chen |
| SCRUM-72 | `[FR-I10] Concurrent Edit Conflict Detection` | Itinerary | Junyang Chen |
| SCRUM-95 | `[UC-E1] Record Expense` | Expenses | Yashi Zhu |
| SCRUM-96 | `[UC-E2] Calculate Share` | Expenses | Yashi Zhu |

加上 `[DELIV] Project proposal`（SCRUM-94）共 10 条，与看板一致。SCRUM-80 已删除，内容并入
SCRUM-72——见 §4.3。

### 4.2 三个 Map 用例改名后的影响

| 卡 | 改名带来的新行为 | 对应需求 |
| --- | --- | --- |
| SCRUM-45 | 「Autocomplete」是新行为：按已输入的部分词实时返回候选 | `FR-M4`（已重写）、`AC-M8` |
| SCRUM-52 | 「Geocode and Cache」是新行为：解析出坐标并保留结果供复用 | `FR-M6`（已重写）、`FR-M9`、`AC-M9` |

> **SCRUM-52 是 Sprint 3 的依赖。** `UC-D1 Generate Draft Itinerary` 会 include 它。改名之后
> 「给定目的地返回候选地点」这层能力不在名字里了，但 `UC-D1` 步骤 4 依赖的正是这层。Junyang
> 和 Molin 需要在 Sprint 2 结束前确认返回结构，否则 Sprint 3 开始时会有意外。

### 4.3 Concurrency 的五张卡合并为四张

看板上原有五张并发相关的卡。SCRUM-72 与 SCRUM-80 是同一件事，已决定合并。

| 卡 | 处置 |
| --- | --- |
| SCRUM-80 | ✅ 已删除，内容并入 SCRUM-72 |
| SCRUM-72 `[FR-I10] Concurrent Edit Conflict Detection` | ✅ 已改名保留。Itinerary 视角的需求条目 |
| SCRUM-73 `[UC-C1]` | 保留。机制本身，`FR-C1`–`FR-C5` |
| SCRUM-74 `[UC-C2]` | 保留，但**改名去掉「and State Merging」** |
| SCRUM-76 `[UC-C3]` | 保留。presence，`FR-C10`–`FR-C14` |

三处要注意：

- **不做 merging。** 冲突是「拒绝并报告，由成员自己重提」，系统不会把两个版本合起来。
  SCRUM-74 现在的 summary 里带「State Merging」，与 `FR-C3`、`AC-C8` 矛盾，必须改。
- **SCRUM-72 和 SCRUM-73 描述同一个机制的两个视角**（需求 vs 用例）。保留两张卡是可以的，
  但建议把 SCRUM-72 降为 SCRUM-73 的 sub-task，否则 tutor 会问为什么同一件事有两张平级卡。
  留下 `[UC-I2][AC-I8]` 这个旧标签则更糟——SCRUM-73 已经是用例卡，两张卡都挂用例编号会让
  看板上分不清哪张才是 `UC-C1`。
- **presence 推翻了一条已结案的决策。** 原 §0.4 和决策 5 写明 presence out of scope。现在
  `UC-C3` 把它加回来了，反转记录在 `Use-Case-Specification.md` §12 决策 9。**不要只改看板不
  改文档**——Q&A 问到时，有反转记录是加分项，没有是减分项。

### 4.4 Sprint 2 的基础设施 Story

| ID | Story | 负责人 |
| --- | --- | --- |
| INFRA-14 | Schema extension for Sprint 2 modules | Shutong Cai |

原计划的 INFRA-8（schema 扩展）与 INFRA-9（Sprint 1 模块集成测试覆盖）已停用。INFRA-14 承接
其中 schema 扩展的部分，理由有二：

1. **表结构需要一个统一的评审点。** `UC-E1` 需要 `Expense` / `ExpenseSplit` 表，`UC-M1` 需要
   活动的坐标字段。没有这张卡，就变成 Yashi 在 SCRUM-95 里建表、Junyang 在 SCRUM-31 里加字段
   ——两人各自改 Shutong 在 INFRA-5 里定下来的共享 schema，没人统一看过。
2. **Shutong 在 Sprint 2 本来没有任何看板记录。** §2 那一整节的论证同样适用于他。

INFRA-9 不重建：Sprint 1 模块的集成测试覆盖已由 Sprint 3 的 INFRA-10 承接。

### 4.5 `UC-C3` 需要一个别的用例都不需要的机制

presence 和变更通知要求服务端主动推给客户端。项目里其他每一个用例都是请求—响应就能满足的。
polling、SSE 还是 websocket 是设计决策，但它是唯一一个被单个用例逼出来的架构决策，应该在
Sprint 2 一开始就定，而不是做到一半才发现 INFRA-2 的 HTTP 封装覆盖不了它。

---

## 5. Sprint 3 看板（16 Sep – 30 Sep，8 条 + 导师反馈后新增 11 条）

### 5.1 用例类 Story

| JIRA | Story | Epic | 负责人 |
| --- | --- | --- | --- |
| SCRUM-59 | `[UC-D1] Generate Draft Itinerary` | AI Draft | Molin Li |
| SCRUM-66 | `[UC-R1] Review Itinerary` | AI Review | Molin Li |
| SCRUM-97 | `[UC-B1] View Budget Summary` | Budget | Yashi Zhu |

`UC-R1` 是全项目唯一的 should-have，如果 Sprint 2 延期，它是第一个该砍的。

### 5.2 基础设施类 Story

| JIRA | ID | Story | 负责人 |
| --- | --- | --- | --- |
| SCRUM-98 | INFRA-10 | 跨模块集成测试 | Yashi Zhu |
| SCRUM-84 | INFRA-11 | NFR-1 性能验证 | Jialin Zheng |
| SCRUM-90 | INFRA-12 | 响应式布局验证 | Junyang Chen |
| SCRUM-86 | INFRA-13 | LLM 调用的密钥与配额处理 | Molin Li |
| SCRUM-148 | INFRA-17 | settlement_transfers 表 | Shutong Cai |

Definition of Done 见 `JIRA-卡片内容清单.md` 第二节。

共 5 个。Sprint 3 的基础设施偏重收尾验证而非搭建，因为 NFR-1、NFR-5 这类要求只有在系统基本
完整时才验得了。

> **INFRA-17 由 INFRA-15 改名而来**，以避开已完成的同号 story。它阻塞 SCRUM-111。

### 5.3 本节此前的三处失准

本文档此前写「Sprint 3 共 7 条，看板与本文档完全一致，一条不差」。核对后并非如此：

| 本文档此前所写 | 看板实际 |
| --- | --- |
| 7 条 | 8 条 |
| 未列 SCRUM-148 | 已存在，INFRA-17，归 Shutong Cai |
| 未列 SCRUM-111 | 存在，`[UC-E3] Settle Up`，含 7 条验收标准与 8 个子任务 |

`SCRUM-111` 曾被误标为 Done 而实际未开工，状态已更正、子任务已认领。写进来是因为它不在 Sprint 3
板上，查板的人找不到它，容易误判结算这块无人跟踪——这个判断我在 PR #44 里就做错过一次。

### 5.4 导师反馈后新增（2026-09-22）

导师在 Sprint 2 检查时提了八点，核心是三条：前端需要视觉工作、交互逻辑要重做、以及项目要有自己
的东西。另外五点是功能举例。全组在 PR #44 投票确定了六项决议，由此产生 11 张新卡。

| 卡 | Epic | 负责人 | 工时 |
| --- | --- | --- | --- |
| `[INFRA-16] Apply the agreed visual design` | Infrastructure | Jialin Zheng | 待估 |
| `[UC-T7] Suggest Trending Destinations` | Trips | Jialin Zheng | 6h |
| `[UC-T10] Recommend Destinations` | Trips | Jialin Zheng | 待估 |
| `[UC-T8] Set a Trip Cover Image` | Trips | Shutong Cai | 6h |
| `[UC-T9] Share a Trip Album` | Trips | Shutong Cai | 5h（最低优先级） |
| `[ITINERARY][BUG] Name the conflicting activity and link to it` | Itinerary | Shutong Cai | 3h |
| `[UI-1] In-trip tab navigation` | Infrastructure | Junyang Chen | 3h |
| `[MAP][BUG] FR-M3: offer a way to resolve unlocated activities` | Map | Junyang Chen | 3h |
| `[UC-M2] Reuse place autocomplete` | Map | Junyang Chen | 4h |
| `[UC-D1]` 三张增强卡 | AI Draft | Molin Li | 9h |

卡片内容见 `JIRA-卡片内容清单.md`。需求条文为 `FR-T38`–`FR-T49`、`AC-T32`–`AC-T46`、`NFR-6`、
`NFR-7`。

**归属不按工时均摊，按谁拥有那部分代码。** INFRA-16 原本分给了只改过 App.css 两次的人，而样式表
七成是另一个人写的——那样产出的规则没人用得上。UI-1 是路由与共享组件，按 Sprint 0 角色表归
Junyang Chen。UC-T8、UC-T9 在 Trips epic 内却归 Shutong Cai：它主要是一个 schema 字段加一条上传
路径，而本项目已经两次因为跨模块工作无人具名而未落地——天气界面与 FR-M3。有确定的人比 epic
边界整齐更要紧。

**UC-T7 与 UC-T10 是两件事。** 前者是目的地输入框在用户输入前展示的下拉推荐；后者是独立的 Explore
功能，按出发城市、人数、日期、预算给三个方案，选中后预填建行程表单。每日活动仍归 UC-D1——UC-T10
提议目的地，不规划它。

这条边界也解释了 UC-D1 的 brief 为何不能改目的地和日期：到那一步行程已经存在、所有成员都看得见，
一句话把它改向会让行程表头描述一趟行程、内容是另一趟。选择去哪属于建行程之前。

> **INFRA-11 的验收口径已明确。** NFR-1 的 500ms 只适用于由本系统自有数据支撑的接口。受外部
> 服务耗时约束的接口（`UC-M3`、`UC-W1`、`UC-D1`、`UC-R1`）不在其内，改由 INFRA-6 设定的超时
> 约束。不写清楚的话，INFRA-11 的结论必然是「未达标」，因为 LLM 调用不可能 500ms 返回。

---

## 6. 基础设施 Story 总览

12 个，全部挂在 `Infrastructure`（SCRUM-75）下。

| ID | Story | Sprint | 负责人 |
| --- | --- | --- | --- |
| INFRA-1 | React 应用骨架与路由 | 1 | Junyang Chen |
| INFRA-2 | 共享组件与 HTTP client 封装 | 1 | Junyang Chen |
| INFRA-3 | API 契约与命名约定 | 1 | Jialin Zheng |
| INFRA-4 | 安全配置 | 1 | Jialin Zheng |
| INFRA-5 | 数据库 schema 初稿（含版本列） | 1 | Shutong Cai |
| INFRA-6 | 外部服务调用模式 | 1 | Molin Li |
| INFRA-7 | 测试约定与集成测试脚手架 | 1 | Yashi Zhu |
| INFRA-14 | Schema extension for Sprint 2 modules | 2 | Shutong Cai |
| INFRA-10 | 跨模块集成测试 | 3 | Yashi Zhu |
| INFRA-11 | NFR-1 性能验证 | 3 | Jialin Zheng |
| INFRA-12 | 响应式布局验证 | 3 | Junyang Chen |
| INFRA-13 | LLM 调用的密钥与配额处理 | 3 | Molin Li |

**按 sprint 分布：** Sprint 1 有 7 个，Sprint 2 有 1 个，Sprint 3 有 4 个。

Sprint 1 重是刻意的：共享基础设施如果不在 Sprint 1 落地，后面每个人都在各自造轮子。Sprint 3
的 4 个不是搭建而是验收。Sprint 2 只有 INFRA-14 一张，因为那个阶段共享地基已经就位，唯一还需
要集中处理的是表结构扩展。

原编号 INFRA-8、INFRA-9 已停用，不重新分配给其他 story。

---

## 7. 看板整理事项

| # | 事项 | 原因 |
| --- | --- | --- |
| 1 | **点 Start sprint 开始 Sprint 1** | 窗口是 18 Aug – 31 Aug，已过去一周而 sprint 未启动，burndown 不记录任何东西。Sprint 1 那 0.25 分看的就是看板上的贡献痕迹 |
| 2 | ✅ 已完成 — 重复的 Expenses epic 已删，保留 SCRUM-87 | |
| 3 | ✅ 已完成 — SCRUM-80 已删，SCRUM-72 已改名 | |
| 4 | ✅ 已完成 — SCRUM-74 已改名 | |
| 5 | Sprint 2、Sprint 3 全部 story 补 due date | 评分标准要求 tasks 带 assignee 和 due date；目前 18 条全空 |
| 6 | SCRUM-94 补 assignee | 目前 Unassigned |
| 7 | SCRUM-44 补 due date | Sprint 1 唯一没有 due date 的卡 |
| 8 | 修正 SCRUM-72 的 due date | 挂着 Aug 31，但卡在 1–15 Sep 的 Sprint 2 里 |
| 9 | 给 12 个 epic 设 assignee | 目前 10 个是 Unassigned |
| 10 | Sprint 2、Sprint 3 补 DELIV 卡 | demo、retrospective、贡献记录三样每个 sprint 都计分，目前只有 Sprint 1 有 |
| 11 | Sprint 2 建卡 `[INFRA-14] Schema extension for Sprint 2 modules`（Infrastructure，Shutong） | `Expense` / `ExpenseSplit` 表和活动坐标字段目前无人跟踪，见 §4.4 |
| 12 | 确认 tutor 已被加入看板 | 与 GitHub organisation 是同样的要求 |
| 13 | ✅ 已完成 — SCRUM-108 `[UC-T5] Remove Member` 已建 | |
| 14 | ✅ 已完成 — SCRUM-91 已补编号 | |

**人均分布（用例类 + INFRA，不含 DELIV）：**

| | Sprint 1 | Sprint 2 | Sprint 3 |
| --- | --- | --- | --- |
| Jialin Zheng | 9 | **0** | 1 |
| Shutong Cai | 5 | 1 | **0** |
| Junyang Chen | 2 | 7 | 1 |
| Molin Li | 2 | **0** | 3 |
| Yashi Zhu | 1 | 2 | 2 |

加上 INFRA-14 后，Sprint 2 仍有 Jialin 和 Molin 两人是零，Junyang 一个人占 64%。其余的空档要么调整
分工，要么在 retrospective 里说明——但不能什么都不做，因为「evidence of individual
contributions」是逐 sprint 看的。

---

## 8. 卡片内容

每张卡的 description 应有的内容——用例卡的验收标准、INFRA 与 DELIV 卡的 Definition of
Done——全部在 **`JIRA-卡片内容清单.md`**，按人分好了段，建卡和校对都用那一份。

那份文件由 `Use-Case-Specification.md` 生成。验收标准要改，先改规格文件，再重新生成，
不要直接改清单，也不要只在 JIRA 上改。

Sub-task 挂在 story 下面，这一层才是个人贡献真正体现的地方。以 `[UC-W1]` 为例：接入外部
天气 API、后端接口、缓存、前端展示、异常态 UI、单元测试。清单里不含 sub-task，各人自己拆。


## 9. 看板与文档的同步方向

本轮以看板为准做了一次反向同步：Sprint 2 的实际排布推翻了文档里三条已结案的决策
（Concurrency 建模、presence 范围、Map 用例命名），文档已按看板改写，反转全部记录在
`Use-Case-Specification.md` §12 决策 6、7、9。

**此后仍然回到 markdown 为源、看板为执行副本。** 先改 markdown 并提 PR，再同步对应 ticket。
本轮之所以要走一次反向，是因为看板上已经建了 20 多张卡、改动量大到重建成本高于改文档；这不是
常规做法。先在看板上改、打算之后再补文档，是这类文档腐烂的标准路径，而且大约两周内 tutor
就能看出来——这次分岔本身就是例子。

如果以后还要反向同步，规则是：**反转必须进决策日志**，不能只改正文。文档里出现过又消失的
决策，比从未出现过的决策更难解释。

每个人录入自己的 story，不要委托给一个人代劳。Q&A 占 0.5 分，问的是每个人自己负责的部分
——自己录一遍是记住它最省事的方式。
