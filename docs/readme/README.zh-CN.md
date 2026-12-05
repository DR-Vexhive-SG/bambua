<h1 align="center">Bambua</h1>

<p align="center"><b>你的钱，清楚又有条理。</b><br>
一款 Android 个人记账应用：简单易用、功能完整、开源。可离线使用。
Bambua 始于 Hanry Franco（H3yK0）的开源个人记账应用的一个分支，
此后更名为 Bambua，并重新设计与扩展。</p>

<p align="center">
  <a href="../../README.md">English</a> ·
  <a href="README.pt-BR.md">Português</a> ·
  <a href="README.es.md">Español</a> ·
  <a href="README.fr.md">Français</a> ·
  <a href="README.de.md">Deutsch</a> ·
  <a href="README.it.md">Italiano</a> ·
  <a href="README.ja.md">日本語</a> ·
  <a href="README.ko.md">한국어</a> ·
  <b>中文</b> ·
  <a href="README.hi.md">हिन्दी</a>
</p>

<p align="center">
  <img src="../../fastlane/metadata/android/zh-CN/images/phoneScreenshots/1.png" width="19%" alt="首页">
  <img src="../../fastlane/metadata/android/zh-CN/images/phoneScreenshots/2.png" width="19%" alt="快速记账">
  <img src="../../fastlane/metadata/android/zh-CN/images/phoneScreenshots/6.png" width="19%" alt="Saldito">
</p>

> 出处：基于 Hanry Franco（H3yK0）的项目，采用 AGPL-3.0 许可。见 [NOTICE](../../NOTICE)。
> 本翻译借助 AI 完成。如果中文表达有不通顺之处，欢迎[提交 issue](https://github.com/DR-Vexhive-SG/bambua/issues)。

## 功能

- **打字或说话记录。** 输入或说出“午餐 12.50 记借记卡”或“电视 500 信用卡分 10 期”。Bambua 会识别金额、类别、账户、日期和期数，你只需核对并保存。
- **月末预测。** 看看按目前的节奏月底还剩多少，以及每天可以花多少。
- **账户与转账。** 现金、银行和钱包集中在一处，可在账户之间转账（v0.1 的"caja"）。
- **CSV 导出**，格式固定（与 Coach 系统的接口）：`Fecha;Tipo;Descripción;Categoría;Cuenta;Destino;Tarjeta;Cuota;Importe;Nota;Deuda`。
- **导入银行流水。** 支持 OFX、CSV、表格（XLSX）或 PDF：先核对清单，再写入。
- **首次启动时的同意**（哥伦比亚第 1581 号个人数据保护法，habeas data）：引导页说明哪些内容留在手机上、开启 Saldito 后它会发送什么，并征得明确同意；另有“哥伦比亚语气”开关（默认为亲切中性）。
- **Saldito，你的理财助手（可选）。** 用自己的话提问，它会提出变更建议；在你于屏幕上确认之前不会写入任何内容，确认时能看到每项变更涉及哪个账户、类别或交易。在你开启之前它始终关闭。免费方案：每天 2 条建议。Saldito Pro：每天 10 条，通过 Google Play 订阅。
- **信用卡、债务、规划、预算、目标和投资**，均继承自 最初的版本。
- **10 种语言和你的货币。** 英语、葡萄牙语、西班牙语、法语、德语、意大利语、日语、韩语、中文和印地语。
- **Material You**、浅色和深色主题、流畅动画。

## 隐私

- 你的财务数据只留在手机上。**应用中使用互联网的只有 Saldito，而且只有在你开启后才会使用。**
- **Saldito 发送的内容：** 你输入的内容，以及财务状况的汇总摘要（状态、可支撑月数、每周余额和收入、连续天数）、类别和目标的名称，以及每个账户的类型。它绝不会发送你的账户或卡片名称、交易或备注。Bambua 的服务器借助 AI 模型提供商处理这些内容，并且不保留任何内容：只保留使用计数，为期 30 天。
- 无需注册，无广告，无追踪，无统计分析。用于 Pro 订阅的 Google Play Billing 库在构建时去掉了它的使用记录器，否则它会向 Google 上报。
- 可用指纹、面容或手机锁屏锁定。
- **自动备份**到手机上的文件夹或你的云盘，可选每天、每周或每月。
- 语音输入使用设备上已安装的语音识别器，且只在你于屏幕上同意后才会启用。打字输入始终可用。
- Bambua 帮你整理、分析并推荐理财习惯。**它不放贷，也不能替代会计师或理财顾问。**

## 从源码构建

要求：JDK 21 和 Android SDK（platform 36）。

```bash
./gradlew assembleDebug      # 调试 APK
./gradlew assembleRelease    # 发布 APK（没有密钥库时未签名）
./gradlew cleanTestDebugUnitTest testDebugUnitTest --no-build-cache   # 自动化测试，会真正运行
```

（直接运行 `testDebugUnitTest` 常常会回答"up-to-date"或"from cache"，什么都不运行。）

包名：`com.bambua.app`。许可：[AGPL-3.0](../../LICENSE)：Bambua 的源代码必须始终以 AGPL-3.0 公开。要用你自己的密钥签名，请创建 `keystore/keystore.properties`，填写 `storeFile`、`storePassword`、`keyAlias` 和 `keyPassword`（切勿公开）。

### 代码结构

| 目录 | 内容 |
|---|---|
| `domain/` | 不依赖 Android 的规则：余额、预测、资金流向、短语解析器和 Coach CSV 导出（`CoachCsv.kt`） |
| `importer/` | 流水读取（OFX、CSV、XLSX、PDF） |
| `data/` | 数据库（Room）、设置、备份、默认类别、Saldito 客户端 |
| `ui/` | 使用 Jetpack Compose 和 Material 3 的界面（引导同意、Saldito 及其确认面板） |
| `notify/` | 提醒（WorkManager） |

上游项目的文档（PRD、视觉指南、流水导入）在 [docs/](../) 中，以葡萄牙语写成。

Saldito 的 AI 引擎不在此仓库中：应用只与 Bambua 的服务器通信，由服务器保管模型提供商的密钥。提示词和服务器是运营者的专有组件。

## 许可证

Copyright © 2026 Hanry Franco（原始代码）。修改部分 © 2026 Bambua 运营者。

本程序是自由软件：你可以根据自由软件基金会发布的 [GNU Affero 通用公共许可证](../../LICENSE)，选择许可证第 3 版或（由你选择）任何更高版本的条款来重新发布和修改它。发布本程序是希望它有用，但**不提供任何担保**。

### 第三方组件

本仓库中的源代码采用 AGPL-3.0。Google Play 上发布的 APK 还链接了 **Google Play Billing Library**（© Google LLC，采用专有的 Android Software Development Kit License），仅用于可选的 Saldito Pro 订阅。它不是 Bambua 代码的一部分，也不在本仓库中：Gradle 在构建时下载它。它用于向 Google 上报 API 使用情况的使用记录器已在构建中排除。详情见 [NOTICE](../../NOTICE)。
