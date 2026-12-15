# Anti-recall V6 深度优化变更日志

> 对应方案文档：`Anti-recall深度优化方案.md`（§0–§15）。每个模块记录实现内容、对应章节、自校验记录。
> 校验命令：`./gradlew :core:test :app:assembleDebug :app:assembleRelease :app:lintDebug :app:connectedDebugAndroidTest`
> （本环境使用 Android Studio JBR + 缓存 Gradle 9.7.1；模拟器 Pixel_10_Pro API 36/37）。

## 模块清单

| # | 模块 | 方案章节 | 实现内容 | 自校验结果 |
|---|---|---|---|---|
| 1 | `core/parse` 解析器 v2 | §5.3、§6、§9、§10 | 兼容旧字段与 §10 紧凑规则格式（`pkg/ver/appVer/senderSplit/groupRule/recallText/kinds/mediaDirs`）；版本 glob 路由 + default 回退降置信度（0.85）；严格模式未命中 → `PARSER_MISS` → 通用规则模糊回退（0.75）；群标题 hints/`senderNeTitle`；数字/比分/时间守卫（含「晚上 8:30 见」）；`[N]/[N条]` 剥离；多行拆分；单聊自身名前缀守卫；`TextNormalizer`（全半角/零宽/emoji/空白/编辑距离）；`DedupKey` 基于规范化文本 | `ParserV2Test` 6、`NotificationNormalizerTest` 17、`ParserConfigTest` 2 全通过；`SampleReplayTest` 3 全通过（微信/QQ 各 32 条合成样本回放） |
| 2 | `core/recall` 撤回引擎 v2 | §5.4、§6、§12 | 四信号权重（A 0.6 / B 0.3 / C 0.6 / D 0.6）、同一消息信号累加、sender 系数（1.0/0.7）、时间窗系数（1.0/0.8）；`RecallCandidate.signals` + CSV 解析；`RecallScorer` 独立纯函数；`AdaptiveRecallThreshold`（0.8 起，>2% 误报 +0.05，上限 0.95，最少 20 样本）；撤回提醒后保留活跃上下文使 A→B 可升级 | `RecallInferenceEngineTest` 15、`RecallScoringV2Test` 4 全通过；仪器 `recallSignalsAccumulateAndFalsePositiveRaisesThreshold` 验证 0.6 疑似 → 0.9 已撤回 → 误报标记阈值 0.8→0.85 |
| 3 | `core/rules` 规则包 | §8、§10 | `RulePackSigner`（维护者签发/测试）、`RulePackVerifier`（信封格式/SHA-256/Ed25519 签名/载荷 Schema 解析）、`RulePackKeys`（占位公钥）、版本与载荷校验失败明确异常 | `RulePackVerifierTest` 6 全通过（合法包、篡改、错误公钥、错误格式、非法正则、单对象/configs 包装）；仪器 `signedRulePackImportRollbackAndVersionGuard` 验证导入/重复版本拒绝/回滚指针/内置回退 |
| 4 | `core/search` 搜索工具 | §6 | `Pinyin`（pinyin4j 全拼/首字母，混合英文数字）、`SearchTokenizer`（CJK 单字分词 + FTS4 短语查询 + 英文前缀） | `SearchAndTextTest` 6 全通过；仪器 `ftsPinyinAndChineseSearchWork` 验证 zs/zhangsan/中文子串与无结果 |
| 5 | `app/data` 数据层 v2 | §5.2、§5.5、§6、§7 | Room v2 + `MIGRATION_1_2`：messages 拼音/三时间戳/解析版本列、recalls.signals、conversations.blacklisted、media.state、events.appVersion、`ruleset` 表；FTS4 影子表 + 触发器 + 历史回填 + LIKE/pinyin 回退；`MessageBatchWriter`（≤50 条或 500ms 单事务）；媒体 OK/MISSING/TOO_LARGE 与 32MB 上限；`RuleSetRepository` 内置规则 + 导入 + 版本递增 + 回滚；`markRecallFalsePositive` 与阈值持久化 | 仪器 13 用例全通过：含 `MigrationInstrumentedTest`（v1 SQLCipher 旧库升级、旧数据保留、新列/表/FTS 存在）、`batchWriterFlushesByTimerAndSize`、`mediaMissingStatePersistedAndDetailQueryExposesIt`；原有 `databaseWritesStayWithinPerformanceBudget` P95<50ms 继续通过 |
| 6 | `app/capture` 捕获层 | §5.3、§5.4、§6、§7、§8、§9、§12 | 启动从 `RuleSetRepository` 加载生效规则（导入/回滚后 `reloadRules`）；`PARSER_MISS` 连续 20 次记录 `RULE_CHECK_TRIGGERED` 并标记规则检查待办；批量写队列接入，撤回前 `flushNow` 保证顺序；媒体三态落库；`RECALLED` 时高优先级提醒（锁屏隐藏正文）并累计自适应阈值；监听断开记录 `PERMISSION_LOST`；无障碍抓屏受开关控制 | 仪器 `CapturePipelineInstrumentedTest` 6 用例全通过（原有捕获/升级/只存撤回/备份/性能/媒体）+ V6 新用例全通过；编译通过 |
| 7 | `app/ui` 界面增强 | §3、§4、§11、§12、§13 | 设置页新增「规则包与场景预设」卡片：规则状态/检查提示/回滚数、导入签名规则包（SAF + 大小限制）、回滚、场景预设（标准/性能/隐私/只存撤回/老人机，联动只存撤回 flush）、撤回提醒开关、抓屏开关、隐私锁（PIN + SHA256，本地锁屏）、厂商自启动引导；撤回列表长按复制/标记误报并联动阈值；撤回 Tab 徽标；消息详情弹窗（发送者/类型/原文/原始·接收·postTime·消息时间/解析规则版本/置信度/撤回归因与信号/媒体三态）；诊断页导出脱敏 JSON；首启 3 步向导；中英文资源补齐 | `:app:compileDebugJavaWithJavac` 通过；模拟器安装启动无崩溃，首启向导步骤 1 正常渲染；lint 无 error；新布局的 TooManyViews 与新增字符串破折号告警已清理 |
| 8 | 文档/可维护性 | §10、§11 | 合成样本库 `core/src/test/resources/samples/wechat-2026.1.json` 与 `qq-2026.1.json`（各 32 条）；待确认清单追加 V6-1~V6-16；本变更日志 | `:core:test` 68 用例全通过（0 失败）；`connectedDebugAndroidTest` 13 用例全通过（0 失败）；`assembleDebug`/`assembleRelease`/`lintDebug` 构建成功 |

## 验收标准对照（方案 §14）

| 阶段 | 验收要求 | 本轮结果 |
|---|---|---|
| S0 抓样 | 2026-12 微信/QQ 样本 ≥30 条/版本 + 回放测试 | 已建立每版本 32 条**合成**样本回放（68 core 测试全通过）；真实抓样仍待完成（见 V6-13） |
| S1 底座 | 解析器 v2 + 去重 + postTime + 0 ANR | 解析器 v2、规范化去重/近似重复、三时间戳落库、单 IO 线程 + 批量写完成；P95<50ms 验证通过；未做长期 ANR 压测 |
| S2 撤回引擎 | 四信号 + 置信度 + 自定义提醒 | 四信号/系数/累加/升级、信号持久化、高优先级提醒、误报自适应完成；真机识别率/误报率需按 V6-4 抓样验证 |
| S3 规则引擎 | JSON 规则 + 签名热更 + 模糊回退 + 诊断页 | JSON 规则 v2、Ed25519 本地签名导入 + 回滚、版本路由、模糊回退、20 次解析未命中触发、诊断页与脱敏导出完成；远程 HTTPS 热更受零外联约束未接线（V6-2） |
| S4 隐私安全 | 零外联、SQLCipher、FLAG_SECURE、日志脱敏 | 无 INTERNET 权限、无网络端点；SQLCipher/FLAG_SECURE/日志脱敏沿用；规则包验签与诊断脱敏新增 |
| S5 媒体/搜索/过滤 | 三路径媒体、FTS、黑名单、保留期 | 媒体三态 + FTS4 + 拼音 + 回退、黑名单/只存撤回/保留期沿用；FTS 相关度排序未实现（V6-12） |
| S6 进化 | 遥测（可选）、自适应阈值、Issue 模板 | 自适应阈值与误报标记完成；可选遥测仅保留默认关闭设置（零外联不采集）；Issue 模板未实现 |

## 明确未在本轮交付的项（详见 `docs/2026-open-questions.md`）

- 时间线日分组粘性头部、撤回置信度分组/会话排行、Elder 大字号/两 Tab 的完整 UI 重构（V6-10）。
- 规则包 HTTPS 远程热更、可选匿名遥测、远端 A/B（V6-2/V6-3）。
- `specialUse` 前台服务（V6-11）；`minSdk 23`（V6-8）。
- 生物识别（当前为本地 PIN，V6-9）；Paging3、相关度×时间衰减排序、VACUUM 空闲窗口。
- 真实设备抓样与正式发布公钥替换（V6-13/V6-14）。
