# 解码 · LayerDecode

在 Android 上选中一段话，点 **解码**，就能提取其中的编码、逐层解开并复制结果。支持批量处理，安装即用。解码在本机完成，**AI 辅助识别默认关闭**。支持 Android 6.0 及以上。

**[English documentation](README.en.md)**

首页标题旁的语言按钮可以选择「跟随系统」「中文」或「English」，选择会保存在本机。

**[下载 APK · 1.5.1](https://github.com/tibbar213/LayerDecode/releases/download/v1.5.1/LayerDecode-1.5.1.apk)** · [操作录屏](https://github.com/tibbar213/LayerDecode/releases/download/v1.5.1/LayerDecode-1.5.1-demo.mp4) · [SHA-256 校验文件](https://github.com/tibbar213/LayerDecode/releases/download/v1.5.1/LayerDecode-1.5.1.apk.sha256) · [全部版本](https://github.com/tibbar213/LayerDecode/releases)

<p align="center">
  <img src="docs/images/selection.png" width="30%" alt="在系统选文菜单中选择解码">
  <img src="docs/images/batch.png" width="30%" alt="批量解码，按选文顺序展示结果">
  <img src="docs/images/choices.png" width="30%" alt="在 QQ 和 A 两个结果中选择">
</p>

LayerDecode decodes text locally on Android. Select or share text to **Decode** to find encoded fragments, review alternatives and copy a layer or the entire batch. The optional AI format assistant is off by default.

## 用法

1. 在其他应用中长按选中文字。可以连同说明、标点或多行内容一起选，注意保留编码末尾的等号和中间的加号。
2. 点「解码」。如果首排没有，先展开「⋮」或「更多」。也可以直接用选区的「分享」→「解码」，或在[首页](docs/images/home-dark.png)粘贴文本。
3. 点「复制并返回」回到原应用，不会改写选区。遇到多种结果，先点选需要的那一项。展开[解码过程](docs/images/steps.png)，可以查看原文和每一步，点右侧图标可单独复制该层。
4. 多段编码会按出现顺序排列。点一行查看过程、切换候选，点右侧图标单独复制。点「复制全部并返回」会把每段选中的结果用换行连接，不加序号。即使界面只显示预览，复制的也是完整内容。

### 试一试

长按选中下面一整行，也可以用 Chrome 打开[纯文本示例](https://raw.githubusercontent.com/tibbar213/LayerDecode/main/docs/sample.txt)。

JUU4JTkzJTlEJUU3JTg5JTk5

第一层 Base64 得到 `%E8%93%9D%E7%89%99`，第二层 URL 解码得到「蓝牙」。

再试试选中下面整句话。三个结果依次是「你好」「蓝牙」「QQ」。展开第 3 段也可以选「A」，复制全部时只有第 3 行会改变。

问候：5L2g5aW9，设备：JUU4JTkzJTlEJUU3JTg5JTk5。缩写：UVE=

短文本和纯数字有时还可以再解一层。比如 `UVE=` 默认保留 `QQ`，`NDg2OQ==` 默认保留 `4869`，需要时可分别切换到 `A` 和 `Hi`。同一组字节也可能有不同读法，例如 `41 42` 可在十六进制的 `AB` 和十进制的 `)*` 之间选择。

### 手动指定格式

没有识别出格式时，先检查选文是否完整。知道格式的话，点结果页的 [「指定格式」](docs/images/choose-format.png)，或在首页点「自动识别」，从同一个列表选择第一层的解码方式。

- **表单 URL**　`Hello+World` 中的加号代表空格时，选「表单 URL（+ 为空格）」得到 `Hello World`。
- **摩尔斯电码**　`... --- ... / .---- ..--- ...--` 得到 `SOS 123`。字符之间用空格，单词之间用斜杠或换行。
- **凯撒密码**　滑到格式列表末尾，选「凯撒密码 · 已知位移」，输入已知的右移量（1–25）。仅处理 A–Z 和 a–z。例如 `VJn=` 的已知位移是 `3`，还原为 `SGk=` 后继续按 Base64 解码为 `Hi`。[查看两层解码过程](docs/images/caesar.png)

### 可选的 AI 辅助识别

1. 打开首页「AI 辅助识别」，打开开关，选择 **Chat Completions** 或 **Responses API**。填写可信服务的 HTTPS 地址、模型名和自己的 API Key。免密服务可以留空。地址可用 `https://api.example.com/v1` 这样的基础地址，也可粘贴完整接口路径。只填域名时默认使用 `/v1`。
2. 点「保存」。保存不会联网。可选的「测试连接」会在确认后用固定示例的格式特征发出一次真实请求，服务商可能收费。修改基础地址后需重新输入密钥，或先「清除 AI 配置」。
3. 例如选中 `Hello+World`，点「解码」→「AI 识别」，来源选「网页表单」。可以先「查看发送的特征」，再决定是否发送。已经有本地结果时，可点「AI 识别完整选文」。每次只分析完整选文的第一层。
4. 如果模型建议「表单 URL」，应用会在本机预览 `Hello World`。点「采用结果」后可查看过程并复制。取消、服务异常或本机无法解码时保留原结果。此例也能直接在「指定格式」中选「表单 URL」，无需联网。

AI 仅能从受支持的文本编码中建议一种格式。它可能判断错误或不给出建议。应用不会把模型返回的自由文本当作解码结果，也不会自动推测密码或密钥。

<p align="center">
  <img src="docs/images/ai-features.png" width="30%" alt="发送前核对服务地址、来源和格式特征">
  <img src="docs/images/ai-preview.png" width="30%" alt="本机预览表单 URL 解码结果">
</p>

截图和录屏中的 AI 流程使用本地 HTTPS 模拟服务，演示从建议到预览的操作。实际效果取决于配置的模型。兼容服务应支持 [Chat Completions 或 Responses](https://developers.openai.com/api/docs/guides/migrate-to-responses) 的非流式 JSON 请求。应用会传入 `store: false`，分别使用 `max_completion_tokens` 或 `max_output_tokens`。如果服务拒绝这些参数，应用会显示错误，不会自动重试。

### GitHub App 或其他应用里没有「解码」？

选中文字后点**选区菜单的「分享」→「解码」**。在 GitHub 里，页面右上角的分享通常会发出仓库网址。只有「复制」时，打开「解码」，点「粘贴」→「开始解码」。

在 Android 11 及以上，还可以按以下步骤尝试让「解码」出现在选文菜单里。[查看 19 秒前后对比录屏](https://github.com/tibbar213/LayerDecode/releases/download/v1.1.0/LayerDecode-menu.mp4)

1. 打开「解码」首页，点[「找不到？」](docs/images/selection-help.png)。
2. 点「在 GitHub 打开本项目」。如果是其他应用，点「选择应用」，再从系统列表中选择。
3. 回到示例，重新长按并展开「更多」。手机重启后可能需要再做一次。

Android 的[选文菜单](https://developer.android.com/reference/android/content/Intent#ACTION_PROCESS_TEXT)由来源应用和系统生成。即使能看到翻译等操作，来源应用也[不一定能查到所有扩展](https://developer.android.com/training/package-visibility/use-cases#custom-text-selection-actions)。从「解码」打开应用时，Android 14 及以上用[共享启动身份](https://developer.android.com/reference/android/app/ActivityOptions#setShareIdentityEnabled(boolean))，Android 11–13 用[请求返回结果](https://developer.android.com/training/package-visibility/automatic)让对方识别调用者。这只对部分情况有效，无法强制修改第三方菜单。

## 识别范围

- Base64、Base64URL、Base32、短 Base58、带边界的 Ascii85。
- Hex、二进制、十进制字节、带反斜杠的八进制字节。
- URL 百分号、Unicode 和 Hex 转义、HTML 命名及数字实体、Quoted-Printable、邮件编码标题、文本 Data URI。
- 自动检查常见字节封装中的 Gzip 和 Zlib，以严格 UTF-8 为主，兼顾 BOM、部分无 BOM 的 UTF-16 和可能为 GB18030 的中文。解压和字符集转换会在相应步骤注明。

自动模式会尝试识别句子、链接参数和多行文本里的编码片段。每段最多给出 3 种不同结果。普通单词、短编号、折行和连续多段编码有时很难区分。可以点「查看选文」核对，或用「指定格式」按**完整选文**重新解码。手动指定只固定第一层，后续继续自动识别。再次打开格式列表，可点底部的「恢复自动识别」。URL 默认保留加号，网页表单的加号代表空格时可选「表单 URL」。

每次最多输入 65,536 个 UTF-16 代码单元，每批最多展示 32 段，每段最多 12 层，单次解压输出上限为 128 KiB。触及批量上限时会提示分段选择，复制全部只包含已列出的结果。来源应用也可能截断特别长的选区。无法得到可读文本时会显示原文和提示。应用不执行脚本、打开解码得到的网址或读取选文指向的文件。

## 隐私

从 1.5.0 起只有一个 APK，仅声明 Android 的 [INTERNET 普通权限](https://developer.android.com/develop/connectivity/network-ops/connecting)，无需运行时授权。新装和从 1.4.0 升级时 AI 均默认关闭。从 1.5.0 覆盖升级会保留原有设置。常规解码不联网，没有无障碍服务、悬浮窗、后台监听、分析 SDK 或历史数据库。

**发送范围**　仅在确认「发送特征」或「发送测试」后才请求配置的服务。请求包括模型名、固定的格式识别指令、选定的来源类别及长度、分组、字符类型、转义和填充标记等特征。选文和解码结果不会作为请求内容发送。短文本的特征仍可能透露部分内容。服务商可看到你的 IP 地址和提供给它的认证信息，可能记录请求并计费。请勿对敏感文本使用 AI。取消无法撤回已经发出的数据。

**密钥与设置**　仅接受 HTTPS 地址，不跟随重定向。API Key 经 [Android Keystore](https://developer.android.com/privacy-and-security/keystore) 管理的密钥加密后保存在本机。地址和模型名保存在应用私有设置中，请勿在这两处填写密钥。关闭开关并保存会保留已有配置，点「清除 AI 配置」可以删除。普通解码无需账号或密钥。

**选文与剪贴板**　结果弹窗是由用户操作启动的普通 Activity。它以取消状态返回，避免系统替换可编辑选区。只在用户点粘贴时主动读取剪贴板，点复制才写入。复制按钮会在支持的系统上标记内容为敏感，减少剪贴板预览泄露。系统、输入法和其他应用仍按各自的剪贴板规则处理复制内容。

「找不到？」里的兼容操作完全可选。系统选择器只把你选定的应用返回给「解码」。打开目标应用时，对方可获知「解码」的应用标识。GitHub 按钮还会传入本项目的公开网址。两个按钮都不会发送输入框、剪贴板或解码结果，也不保存应用列表。打开外部应用后，它可能自行联网。

## 构建

使用 JDK 17、Android SDK Platform 37、Build Tools 36.0.0、Gradle Wrapper 9.6.0 和 Android Gradle Plugin 9.5.3。设置 `ANDROID_HOME` 为 SDK 路径，或由 Android Studio 写入本机的 `local.properties`。首次构建需下载未缓存的构建工具。Android 应用运行时不依赖第三方库。

在 Linux 和 macOS 上运行

```sh
./gradlew :app:test :app:lintDebug :app:assembleDebug :app:assembleRelease
```

在 Windows PowerShell 中运行

```powershell
.\gradlew.bat :app:test :app:lintDebug :app:assembleDebug :app:assembleRelease
```

调试包在 `app/build/outputs/apk/debug/`。正式构建会先生成未签名 APK。在 Windows 上可用以下命令签署自己的版本。

```powershell
.\tools\sign-release.ps1
```

脚本默认在 `work/signing/` 使用本机专用签名密钥，首次运行且密钥不存在时才生成。需要覆盖安装后续版本时，务必妥善保留该目录中的密钥和密码文件。源码包不含签名材料。使用新密钥签名的版本无法直接覆盖其他签名的同包名版本。

## 验证

核心测试位于 `app/src/test`，覆盖混排提取、批量顺序、候选切换、折行、多层组合、中英文、表情、错误输入、解压边界、普通文字误判、随机往返、已知位移、摩尔斯电码、服务地址校验、格式特征和两套 API 的请求与响应。单元测试不会联网调用模型。HTML 实体表已随源码提供，只有重新生成时才需要运行 `python tools/entities.py`。

可选的独立测试应用在 `qa/selection-host`，不包含在交付 APK 内。需要复测跨应用行为时，先在测试设备安装「解码」，再运行以下命令安装测试应用。

```powershell
.\gradlew.bat -PwithSelectionHost :selectionHost:installDebug
```

打开「选文测试」，分别长按只读行、可编辑行选取原文，通过系统菜单选择「解码」。两行预期分别得到「解码成功」和「你好」。点「复制并返回」后点「粘贴并核对」，检查结果及输入框原文。在页面底部长按并全选批量示例，或点「分享批量示例」，把第 3 段改选为「A」，复制全部并返回，粘贴后应依次得到「你好」「蓝牙」「A」三行。另有普通文本、超长输入、批量上限与多页全文的检查按钮。

点「分享普通文本」，应看到原文和「指定格式」，没有单独的格式按钮。打开格式列表，确认常见编码排在前面，滑到底部可见摩尔斯电码和凯撒密码。取消选择后原文不变。开启 AI 后重复检查，查看本机结果时不会自动发送请求。

在 Android 11 及以上复测应用可见性时，用 `./gradlew -PwithSelectionHost :selectionHost:installLimited` 安装「选文测试（受限）」。这个版本去掉了选文扩展的查询声明。先在全新安装的受限版中长按只读行检查菜单，再通过「解码」→「找不到？」→「选择应用」打开受限版，在同一行重复测试。若系统原先按应用可见性过滤了「解码」，第二次就有机会在菜单里看到它。

## 许可证

本项目的原创代码按 [MIT 许可证](LICENSE) 开放。Gradle Wrapper 与 HTML 实体表的来源及许可见 [第三方说明](THIRD_PARTY_NOTICES.md)。

## 致谢

感谢 [LINUX DO](https://linux.do/) 社区的佬友们分享实用的开源工具和开发经验。
