# Anti-recall（2026 重构版）

在 Android 设备上留存 **自己的** 微信 / QQ / TIM 会话记录，并在消息被撤回后还原原文。
仓库从 2023 年开源快照（v5.1.5）重构而来，2026 版按「通知为主路径、无障碍为增强」重写捕获层，
并移除全部联网、支付与自动更新代码。

> 合规提醒：本项目基于通知使用权与无障碍服务实现个人设备上的消息留存，须遵守当地法律法规与平台协议。
> 仅用于留存自己的会话记录，不得用于未经同意的他人通信监控。上架 Google Play 需申报相关用途并遵守 Play 政策。

## 架构

```
通知监听 ─┐
无障碍增强 ┼─► NotificationNormalizer ─► CaptureFilterPolicy ─► Room + SQLCipher
缓存媒体  ─┘        （MsgEnvelope）              │                       │
                                                └─► RecallInferenceEngine ─┘
```

- **Capture**：`NotificationListenerService` 为主路径，解析 MessagingStyle / 折叠通知 / 原始 postTime；
  `AccessibilityService` 只识别「X撤回了一条消息」，不做全量抓屏。
- **Normalizer**：统一输出 `MsgEnvelope`，规则来自 `core/src/main/resources/parsers/*.json`，
  可按微信/QQ 版本替换，不把字段写死在代码里。
- **RecallInference**：通知更新对比、通知移除、无障碍文本三路信号；
  置信度 = 文案命中 0.6 + 时间窗 0.2 + sender 匹配 0.2，≥0.8 标「已撤回」，≥0.5 标「疑似」。
- **Store**：单库多表（conversations / senders / messages / media / recalls / events），
  `dedupKey` 唯一约束去重，WAL，后台单线程写入；数据库由 SQLCipher 加密，口令经 Android Keystore AES-GCM 包裹。
- **Media**：路径①通知大图；路径②在用户授予「所有文件访问」后按 mtime 关联目标 App 缓存；
  路径③长按消息用系统文件选择器手动关联。
- **UI**：会话 / 撤回 / 媒体画廊 / 设置四个标签页，全文搜索与筛选、会话与发送人黑名单、只存撤回模式、
  媒体配额、统计诊断、主题切换、TXT/HTML/JSON 导出、加密备份与恢复；所有页面 `FLAG_SECURE` 禁止截屏。
- **Backup**：Argon2id（64 MB / 3 次 / 2 并行）+ AES-256-GCM + HMAC-SHA256，格式 `ARBK/1`。

## 模块

| 模块 | 说明 |
|---|---|
| `:core` | 纯 JVM 捕获核心：模型、解析器、去重、撤回推断、过滤器、日志脱敏；带单元测试 |
| `:app` | Android 应用：Room + SQLCipher、通知/无障碍服务、会话与撤回归档 UI |
| `legacy/app` | 2023 年开源快照，仅作审计参考，不参与 Gradle 构建 |

## 构建

前置：JDK 17+、Android SDK（compileSdk 37）、Android Studio 或命令行 Gradle。

```bash
./gradlew :core:test
./gradlew :app:assembleDebug
./gradlew :app:connectedDebugAndroidTest   # 需要已启动的模拟器/真机
```

产物：`app/build/outputs/apk/debug/app-debug.apk`（release 为未签名包，需自行配置签名）。

## 使用

1. 安装后打开应用，按提示开启 **通知使用权**（必需）。
2. 可选：开启 **无障碍增强**，用于补全聊天页内的撤回文案识别。
3. 可选：开启 **所有文件访问**，启用媒体路径②自动关联；不授权仍可使用通知大图与手动关联。
4. 建议将应用加入电池优化白名单，减少后台被系统杀死。
5. 微信需在「设置 → 消息通知」中开启 **显示消息详情**，否则只能记录「内容被隐藏」事件。
6. 设置页可导出 TXT/HTML/JSON，或使用口令做加密备份/恢复；恢复为合并导入，按 `dedupKey` 去重。

## 隐私

- 未申请 `INTERNET` 权限，代码中没有任何 HTTP/HTTPS 端点；媒体也不会从网络下载。
- 消息、撤回记录与媒体仅保存在应用私有目录；数据库使用 SQLCipher 加密。
- 备份文件使用口令派生密钥加密，错误口令会被 GCM/HMAC 拦截。
- 日志只输出长度/哈希前缀或异常类型，不输出消息正文。
- 卸载应用会同时删除数据库、媒体与 Keystore 密钥。

## 与 2023 快照的差异

- 删除明文 HTTP 支付/验证码/更新模块与支付宝 SDK。
- 删除「每会话动态建表」与节点树全量日志。
- 微信从「只备份通知文本」升级为 MessagingStyle 解析 + 撤回推断；QQ/TIM 通知路径同样适配。
- 新增原始时间、去重、消息类型、会话/发送者维度、事件日志与保留期清理。
- 新增媒体三路径、搜索、画廊、黑名单、只存撤回、配额清理、加密备份与导出、中英文资源。

实施过程中记录的待实测/待确认项见 [docs/2026-open-questions.md](docs/2026-open-questions.md)。

## License

见 [LICENSE](LICENSE)。
