<p align="center"><a href="README.md">English</a> · <a href="README.ko.md">한국어</a> · <a href="README.ja.md">日本語</a> · <b>简体中文</b></p>

<p align="center">
  <picture>
    <source media="(prefers-reduced-motion: reduce) and (prefers-color-scheme: dark)" srcset="docs/media/readme/hero-still-zh-dark.webp">
    <source media="(prefers-reduced-motion: reduce)" srcset="docs/media/readme/hero-still-zh-light.webp">
    <source media="(prefers-color-scheme: dark)" srcset="docs/media/readme/hero-zh-dark.webp">
    <img src="docs/media/readme/hero-zh-light.webp" alt="OpenPhoneUse：说一声，手机就动起来。让它帮忙准备睡觉，手机就会自己打开深色模式和勿扰模式、调暗屏幕，并设好 6:40 的闹钟。" width="100%">
  </picture>
</p>

<h1 align="center">OpenPhoneUse：开源的 Android 手机 AI 智能体</h1>

<p align="center">
  <b>OpenPhoneUse 是一款免费开源的 Android 应用，让 AI 替你操作手机。</b><br>
  用平常说话的方式提出要求，它会读屏幕、点按、输入、在应用之间切换，直到把事情办完。<br>
  这类应用也叫 phone use 或 mobile use 智能体（手机操作智能体）。无需电脑、root 或 ADB。
</p>

<p align="center">
  <a href="https://github.com/joungminsung/OpenPhoneUse/releases/download/v1.0.0-beta.1/OpenPhoneUse-v1.0.0-beta.1.apk"><picture><source media="(prefers-color-scheme: dark)" srcset="docs/media/readme/download-zh-dark.webp"><img src="docs/media/readme/download-zh-light.webp" alt="下载 Android 版 OpenPhoneUse" height="56"></picture></a>
</p>

<!-- RELEASE 1.0.0: 发布 1.0.0 后，请删除这一行以及“安装”中的版本说明。 -->
<p align="center"><sub>按钮下载的是预发布版 <b>1.0.0 Beta 1</b>（OpenPhoneUse-v1.0.0-beta.1.apk）。需要之前的稳定版？<a href="https://github.com/joungminsung/OpenPhoneUse/releases/download/v0.0.10/OpenPhoneUse.apk">下载 0.0.10</a>。</sub></p>

<p align="center"><sub>Android 11 及以上 · 免费，MIT 许可证 · <a href="#安装">安装方法</a> · <a href="https://joungminsung.github.io/OpenPhoneUse/">网站</a></sub></p>

## 说一次，就办完

它像人一样看着屏幕操作，所以你手机里的应用直接就能用，不需要专门适配。

<p align="center">
  <picture><source media="(prefers-color-scheme: dark)" srcset="docs/media/readme/prices-zh-dark.webp"><img src="docs/media/readme/prices-zh-light.webp" alt="你说：比一比 AirPods Pro 3 的价格。它查看三家商店，给出带链接的价格表。" width="264"></picture>
  <picture><source media="(prefers-color-scheme: dark)" srcset="docs/media/readme/bigger-zh-dark.webp"><img src="docs/media/readme/bigger-zh-light.webp" alt="你说：这是给爸爸用的，全部调大。它把字体和显示大小都调到最大。" width="264"></picture>
  <picture><source media="(prefers-color-scheme: dark)" srcset="docs/media/readme/sunset-zh-dark.webp"><img src="docs/media/readme/sunset-zh-light.webp" alt="你说：日落前 30 分钟设个闹钟。它查好日落时间，设好闹钟。" width="264"></picture>
</p>

- **比价格。** 它查看亚马逊、百思买和沃尔玛的价格，再给你一张带链接的表格，并指出哪家最便宜。
- **帮家人设置手机。** 它找到对应的设置，把字体和显示大小调到最大，并开启粗体。
- **先查，再办。** 它先查今天的日落时间，再设好闹钟。

你还可以问坐公交地铁怎么走最快，或者让它把 YouTube 通知全部关掉。说话或打字都行。你让它记住的事，它会记住。

<sub>示例由<a href="docs/BENCHMARK.md">我们的测试任务</a>缩写而成。</sub>

## 看看真实的应用

让它给妈妈订花，它会打开花店，在付款前停下来问你，然后告诉你什么时候送到。

<p align="center">
  <picture><source media="(prefers-reduced-motion: reduce)" srcset="docs/media/readme/app-running-en-light.webp"><img src="docs/media/readme/app-demo-en.webp" alt="OpenPhoneUse 的屏幕录像：输入要求后，智能体打开花店，付款前先询问，下单后汇报结果。" width="264"></picture>
  <picture><source media="(prefers-color-scheme: dark)" srcset="docs/media/readme/app-chat-en-dark.webp"><img src="docs/media/readme/app-chat-en-light.webp" alt="聊天中已完成的任务：春日花束已下单，明天上午 11 点送达。" width="264"></picture>
</p>

<sub>这里和下一节的手机画面，都是在模拟器上截取的 1.0.0 Beta 1 真实界面（应用界面只有英文和韩文，这里显示英文）。花店是虚构的，回答来自演示用模型，因此不能说明真实模型的速度或能力。本页其他图片是插画。</sub>

## 决定权始终在你

<p align="center">
  <picture><source media="(prefers-color-scheme: dark)" srcset="docs/media/readme/app-confirm-en-dark.webp"><img src="docs/media/readme/app-confirm-en-light.webp" alt="付款前的确认界面：拒绝（Deny）和允许付款（Allow payment）按钮" width="264"></picture>
  <picture><source media="(prefers-color-scheme: dark)" srcset="docs/media/readme/app-running-en-dark.webp"><img src="docs/media/readme/app-running-en-light.webp" alt="智能体在 Chrome 中操作，屏幕上显示停止（Stop）按钮" width="264"></picture>
</p>

- **付款之前先问你。** 只要识别出是付款或更改安全设置，它每次都会问，而且这项确认无法关闭。但它也可能识别不出来，例如按钮没有可读取的名称，所以在购物和银行应用中请看着它操作。
- **删除或发送之前也会问。** 例外有两种：你要求删除某一项且它可以恢复，或者你已经说明了收件人和原文。发送确认可以在设置中关闭，但在它读过网页等外部内容之后，即使关闭也会问。
- **随时可以停。** 它工作时，停止按钮一直显示在屏幕上。
- **密码由你来输。** 它会把手机交还给你并等待。

**无障碍权限意味着什么**

它让 OpenPhoneUse 能够读取屏幕内容并替你点按。这是很高的权限，没有它，应用就无法操作手机。你可以随时在 Android 设置中关闭。

**哪些内容会离开手机**

- **发给你选择的 AI 提供商：** 你的消息、它所操作屏幕的文字和截图，以及任务需要的内容，例如照片、文件名、联系人、日程、短信、通知、位置或已保存的记忆。
- **发给 OpenStreetMap：** 地点搜索词和你查看的地图区域。
- **发给手机的语音识别服务：** 使用语音输入时你说的话。在有些手机上，这是在线服务。
- **发给你自己连接的服务：** 传给该服务的内容。
- **发给我们：** 什么都没有。我们没有服务器。

AI 仍然可能出错，任何检查都无法做到万无一失。在重要账号中使用时，请看着它操作。[隐私政策（英文）](docs/PRIVACY.md) · [安全检查的工作方式](docs/ARCHITECTURE.md#safety) · [报告安全问题](SECURITY.md)

## 用哪个 AI，由你选

<p align="center">
  <picture><source media="(prefers-color-scheme: dark)" srcset="docs/media/readme/models-zh-dark.webp"><img src="docs/media/readme/models-zh-light.webp" alt="选择 AI：ChatGPT、Claude、Gemini、Grok、OpenRouter 或 Ollama" width="100%"></picture>
</p>

用现有的 ChatGPT 套餐登录，或填入 OpenAI、Claude、Gemini、Grok 或[其他服务](docs/MODELS.md)的 API 密钥。任务需要的内容会从手机直接发给该提供商。没有 OpenPhoneUse 账号、服务器或使用分析，代码以 MIT 许可证公开。

## 说一次，以后自动做

<p align="center">
  <picture><source media="(prefers-color-scheme: dark)" srcset="docs/media/readme/routines-zh-dark.webp"><img src="docs/media/readme/routines-zh-light.webp" alt="例行任务：一到公司就调成静音。可以按时间、地点、通知、设备或日程启动。" width="100%"></picture>
</p>

说一句 *“一到公司就调成静音”*，它就会变成例行任务。可以在指定时间、到达某地、收到通知、连接设备时，或在日程开始前启动。

## Skydive：它看着屏幕，你开口就行

<p align="center">
  <picture><source media="(prefers-color-scheme: dark)" srcset="docs/media/readme/skydive-zh-dark.webp"><img src="docs/media/readme/skydive-zh-light.webp" alt="Skydive 悬浮在地图上，听到“把那边放大”后圈出那个位置" width="100%"></picture>
</p>

如果你的 ChatGPT 套餐包含 OpenAI Skydive，就可以让它悬浮在任何应用上方，用语音或文字下达要求。它会实时看着屏幕进行操作。

> [!WARNING]
> **OpenPhoneUse 中的 Skydive 是非官方功能。** 它使用 OpenAI 未公开的连接，随时可能失效，**OpenAI 也可能限制你登录的账号**。会话期间，其他应用的画面会以实时视频发送给 OpenAI；你说话时，麦克风的声音也会发送过去。

它是可选功能。在你登录并下达指令之前，不会建立任何连接。它只靠屏幕上的文字判断是否涉及付款或删除，请务必看着它操作。[使用 Skydive 之前请先阅读](docs/SKYDIVE.md)

## 安装

<!-- RELEASE 1.0.0 -->
本页介绍的是 **1.0.0**。它的第一个测试版 **1.0.0 Beta 1** 已作为预发布版发布：[下载 OpenPhoneUse-v1.0.0-beta.1.apk](https://github.com/joungminsung/OpenPhoneUse/releases/download/v1.0.0-beta.1/OpenPhoneUse-v1.0.0-beta.1.apk)（[校验和](https://github.com/joungminsung/OpenPhoneUse/releases/download/v1.0.0-beta.1/OpenPhoneUse-v1.0.0-beta.1.apk.sha256)、[发布说明](https://github.com/joungminsung/OpenPhoneUse/releases/tag/v1.0.0-beta.1)）。它带有 Skydive 和新设计。这是测试版本，可能还有不完善的地方。

顶部按钮和二维码下载的也是这个测试版。之前的稳定版 **0.0.10** 界面不同，也没有 Skydive：[下载 0.0.10](https://github.com/joungminsung/OpenPhoneUse/releases/download/v0.0.10/OpenPhoneUse.apk)。

<table>
<tr>
<td align="center" width="150"><a href="https://github.com/joungminsung/OpenPhoneUse/releases/download/v1.0.0-beta.1/OpenPhoneUse-v1.0.0-beta.1.apk"><img src="docs/media/download-qr-beta.png" alt="下载 OpenPhoneUse APK 的二维码" width="130"></a></td>
<td><b>在手机上：</b><a href="https://github.com/joungminsung/OpenPhoneUse/releases/download/v1.0.0-beta.1/OpenPhoneUse-v1.0.0-beta.1.apk">下载 APK</a>。<br><b>在电脑上：</b>用手机扫描二维码。<br><sub>1.0.0 Beta 1（预发布版）。<a href="https://github.com/joungminsung/OpenPhoneUse/releases">所有版本与校验和</a></sub></td>
</tr>
</table>

1. **打开下载的文件，** 并在 Android 询问时允许安装。
2. **允许它操作屏幕。** 前往 **设置 → 无障碍 → OpenPhoneUse** 并开启。
3. **连接 AI。** 在应用设置中选择 **Continue with ChatGPT**，或粘贴 API 密钥。
4. **试着提个要求。** 先从 *“打开勿扰模式”* 开始。

<details>
<summary><b>开关是灰色的，或者出现了警告</b></summary>

- **无障碍开关是灰色的。** 对于不是从 Play 商店安装的应用，Android 13 及以上版本经常会这样限制。前往 **设置 → 应用 → OpenPhoneUse → ⋮ → 允许受限制的设置**，然后重新开启。
- **提示建议扫描应用，或已拦截有害应用。** Google Play 保护机制可能会显示这类提示。Google 没有说明原因，但 OpenPhoneUse 确实需要较高的权限。你可以用与所下载 APK 同一发布中的 `.sha256` 文件（测试版为 `OpenPhoneUse-v1.0.0-beta.1.apk.sha256`）核对文件、阅读源代码，或[自行构建](CONTRIBUTING.md#set-up-your-machine)，再决定是否安装。如果继续，请选择仍要安装，并保持 Play 保护机制开启。
- **提示应用未安装。** 如果装过旧的测试版，请先卸载。

</details>

## 常见问题

### OpenPhoneUse 是什么？
OpenPhoneUse 是一款免费开源的 Android 应用，让 AI 智能体替你操作手机。你说出要做的事，它就会读屏幕、点按、输入、切换应用，把事情办完。

### 需要电脑、root、ADB 或 Shizuku 吗？
不需要。OpenPhoneUse 只靠手机就能运行。开启一项 Android 无障碍权限，再连接 AI 即可。[与宏、ADB 和 root 工具的区别](docs/ARCHITECTURE.md#compared-with-other-ways-to-automate-android)

### OpenPhoneUse 多少钱？
应用免费。AI 费用付给你选择的提供商：用 ChatGPT 登录会消耗套餐用量，API 密钥则按用量计费。[模型与费用](docs/MODELS.md)

### 它能操作哪些应用？
几乎所有应用都可以，包括游戏和地图。部分银行、票务和支付应用禁止截屏，它不会操作这些应用，而会告诉你这一步需要自己完成。

### 让 AI 操作手机安全吗？
它是在真实手机上操作的 AI，可能会出错。识别出付款或安全设置更改时，它会先问你；它从不代你输入密码；按下停止，它就会停。但它也可能漏掉有风险的步骤，所以在重要账号中请看着它操作。

### OpenPhoneUse 有 iPhone 版吗？能在 Google Play 商店下载吗？
都没有。OpenPhoneUse 支持 Android 11 及以上版本，需要从 GitHub 安装。

<details>
<summary><b>更多问题</b></summary>

### 什么是 AI 手机智能体（手机 AI 智能体）？
AI 手机智能体是一种像人一样使用手机应用来完成任务的 AI。它看屏幕，决定点哪里、输入什么，检查结果，然后重复这个过程，直到任务完成。它也叫 mobile use 智能体或 phone use 智能体。

### 有没有能操作 Android 手机的开源 AI 智能体？
有。OpenPhoneUse 是开源（MIT）的 Android 应用，直接操作你手机上的应用，使用哪个 AI 模型也由你选择。它在手机屏幕上工作，所以手机需要开着；它也没有自己的通话号码。

### OpenPhoneUse 的 Skydive 是什么？
Skydive 是 OpenPhoneUse 1.0.0 的可选功能，面向 ChatGPT 套餐包含 OpenAI Skydive 的用户。它可以悬浮在任何应用上方，你说话或打字，它一边实时看屏幕一边操作。它是非官方功能，随时可能无法使用。[使用 Skydive 前请先阅读](docs/SKYDIVE.md)

### 支持哪些 AI 模型？
支持 ChatGPT、Claude、Gemini、Grok，以及 OpenRouter、Groq 等兼容 OpenAI API 的服务，也可以使用在手机上运行的模型服务器，例如 Ollama。模型必须支持工具调用。

### 它工作时我还能用手机吗？
它在你眼前的屏幕上工作，不会藏在后台。使用分屏时，你可以在另一半屏幕使用其他应用，小窗口会显示它的进度。

### OpenPhoneUse 速度有多快？
取决于任务、AI 模型和手机。每一步都要等模型回复，所以跨多个应用的任务比只改一个设置要慢。每次运行的日期、版本、设备和模型都写在[基准测试](docs/BENCHMARK.md)中（英文）。

### 支持哪些语言？
应用菜单有英文和韩文。你可以用中文提出要求，智能体会按要求用你的语言回答。

</details>

## 面向开发者

OpenPhoneUse 使用 Kotlin 和 Jetpack Compose 编写。欢迎提交 Issue 和 Pull Request。以下文档为英文。

[架构](docs/ARCHITECTURE.md) · [构建与贡献](CONTRIBUTING.md) · [基准测试](docs/BENCHMARK.md) · [模型](docs/MODELS.md) · [更新日志](CHANGELOG.md) · [安全](SECURITY.md) · [引用](CITATION.cff)

## 许可证

[MIT](LICENSE)。OpenPhoneUse 是独立项目，与 OpenAI、Anthropic、xAI、Google、Samsung 没有关联，也未获得其认可。请使用自己的账号，并自行承担风险。
