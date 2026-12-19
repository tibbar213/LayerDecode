# 解码 · LayerDecode

在 Android 上选中文字，点 **解码**，就能查看并复制多层解码结果。全程离线，无需申请任何权限。支持 Android 6.0 及以上。

**[下载 APK · 1.1.0](https://github.com/tibbar213/LayerDecode/releases/download/v1.1.0/LayerDecode-1.1.0.apk)** · [18 秒操作录屏](https://github.com/tibbar213/LayerDecode/releases/download/v1.0.0/LayerDecode-demo.mp4) · [SHA-256 校验文件](https://github.com/tibbar213/LayerDecode/releases/download/v1.1.0/LayerDecode-1.1.0.apk.sha256) · [全部版本](https://github.com/tibbar213/LayerDecode/releases)

<p align="center">
  <img src="docs/images/selection.png" width="30%" alt="在系统选文菜单中选择解码">
  <img src="docs/images/steps.png" width="30%" alt="查看 Base64 和 URL 两层解码过程，复制蓝牙">
  <img src="docs/images/home-dark.png" width="30%" alt="深色模式下手动输入和粘贴文本">
</p>

An offline Android text decoder. Select text, tap **解码** in the selection menu and copy the result from any layer. The app also accepts plain text from the share sheet. The interface is in Simplified Chinese.

## 用法

1. 在其他应用中长按选中完整的编码文本。保留末尾的等号和中间的加号。
2. 点「解码」。如果首排没有，先展开「⋮」或「更多」。
3. 底部弹窗会自动显示结果。点「复制结果」，再点右上角关闭或按系统返回。应用不会把结果写回选区。
4. 展开「解码过程」查看原文和各层结果。点某一行可阅读全文，点右侧的复制图标只会复制该层。即使只显示预览，「复制结果」仍会复制全文。

长按选中下面一整行，也可以用 Chrome 打开[纯文本示例](https://raw.githubusercontent.com/tibbar213/LayerDecode/main/docs/sample.txt)。

JUU4JTkzJTlEJUU3JTg5JTk5

第一层 Base64 得到 `%E8%93%9D%E7%89%99`，第二层 URL 解码得到「蓝牙」。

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

默认按普通 URL 规则保留加号。网页表单的加号代表空格时，在「指定格式」中选择「表单 URL」。自动判断存在歧义，尤其是短字符串和纯数字。手动选择只固定第一层，后续继续自动识别。解得过多时，请在「解码过程」复制正确的中间层。

每次最多输入 65,536 个 UTF-16 代码单元，最多展示 12 层文本结果，单次解压输出上限为 128 KiB。来源应用也可能截断特别长的选区。无法得到可读文本时会显示原文和提示。应用只处理文本编码，不执行脚本、打开网址、读取文件或尝试解密。

## 隐私

发布版没有声明任何 Android 权限，没有联网、无障碍服务、悬浮窗、后台监听或历史数据库。结果弹窗是由用户操作启动的普通 Activity。它以取消状态返回，避免系统替换可编辑选区。只在用户点粘贴时主动读取剪贴板，点复制才写入。复制按钮会在支持的系统上标记内容为敏感，减少剪贴板预览泄露。系统、输入法和其他应用仍按各自的剪贴板规则处理复制内容。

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

核心测试位于 `app/src/test`，覆盖多层组合、中英文、表情、错误输入、解压边界、普通文字误判以及随机往返。HTML 实体表已随源码提供，只有重新生成时才需要运行 `python tools/entities.py`。

可选的独立测试应用在 `qa/selection-host`，不包含在交付 APK 内。需要复测跨应用行为时，先在测试设备安装「解码」，再运行以下命令安装测试应用。

```powershell
.\gradlew.bat -PwithSelectionHost :selectionHost:installDebug
```

打开「选文测试」，分别长按只读行、可编辑行选取原文，通过系统菜单选择「解码」。两行预期分别得到「解码成功」和「你好」。复制并关闭弹窗，点「粘贴并核对」，检查结果及输入框原文。另有分享、普通文本、超长输入与多页全文的检查按钮。

在 Android 11 及以上复测应用可见性时，用 `./gradlew -PwithSelectionHost :selectionHost:installLimited` 安装「选文测试（受限）」。这个版本去掉了选文扩展的查询声明。先在全新安装的受限版中长按只读行检查菜单，再通过「解码」→「找不到？」→「选择应用」打开受限版，在同一行重复测试。若系统原先按应用可见性过滤了「解码」，第二次就有机会在菜单里看到它。

## 许可证

本项目的原创代码按 [MIT 许可证](LICENSE) 开放。Gradle Wrapper 与 HTML 实体表的来源及许可见 [第三方说明](THIRD_PARTY_NOTICES.md)。

## 致谢

感谢 [LINUX DO](https://linux.do/) 社区的佬友们分享实用的开源工具和开发经验。
