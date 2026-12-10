<p align="center"><img src="docs/icon.png" alt="Outline Splitter 应用图标" width="120"></p>

<h1 align="center">Outline Splitter</h1>

<p align="center"><b>在 Android 上按书签（目录）拆分 PDF 文件</b><br>
完全离线 · 无联网权限 · 界面支持 11 种语言</p>

<p align="center">
<a href="LICENSE"><img alt="许可证" src="https://img.shields.io/badge/%E8%AE%B8%E5%8F%AF%E8%AF%81-Apache--2.0-blue"></a>
<img alt="Android" src="https://img.shields.io/badge/Android-8.0%2B-3DDC84">
<a href="../../releases/latest"><img alt="版本" src="https://img.shields.io/badge/%E7%89%88%E6%9C%AC-4.0-brightgreen"></a>
<img alt="离线" src="https://img.shields.io/badge/%E8%81%94%E7%BD%91-%E4%B8%8D%E9%9C%80%E8%A6%81-lightgrey">
</p>

<p align="center"><a href="README.md">English</a> · <a href="README.de.md">Deutsch</a> · <a href="README.fr.md">Français</a> · <a href="README.ru.md">Русский</a> · <b>中文</b> · <a href="README.hi.md">हिन्दी</a></p>

---

Outline Splitter 会沿着 PDF 的书签（即 PDF 阅读器目录中显示的条目）把一个 PDF 拆成多个 PDF。你可以按章、按节各得到一个文件，
也可以只导出你选中的条目。一切都在手机上完成；应用没有联网权限，不会向任何地方发送任何内容。

它的特点是**不丢任何东西**。批注（包括其他应用写入的自定义数据）、表单字段、书签本身、链接、附件、图层、元数据、语言和页面标签
都会带入每一个部分。指向其他章节的链接会改为指向对应的部分文件，指向不在该文件中的页面的引用会被清除——因此各部分加起来几乎
不比原文件大。

<table align="center">
<tr>
<td align="center"><img src="docs/screenshots/zh/1_language.png" width="230"><br><sub>首次启动：选择语言</sub></td>
<td align="center"><img src="docs/screenshots/zh/2_start.png" width="230"><br><sub>按层级拆分整个 PDF</sub></td>
<td align="center"><img src="docs/screenshots/zh/3_select.png" width="230"><br><sub>从书签中选择条目</sub></td>
</tr>
<tr>
<td align="center"><img src="docs/screenshots/zh/4_running.png" width="230"><br><sub>进度、已用时间与剩余时间</sub></td>
<td align="center"><img src="docs/screenshots/zh/5_finished.png" width="230"><br><sub>结果</sub></td>
<td align="center"><img src="docs/screenshots/zh/6_settings.png" width="230"><br><sub>设置：语言列表</sub></td>
</tr>
</table>

## 安装

1. 从[最新发布版本](../../releases/latest)下载 `Outline-Splitter-4.0.apk`。
2. 在手机上打开该文件。第一次安装时，Android 会询问是否允许从浏览器或文件管理器安装应用。
3. 可选——校验下载：该 APK 使用自行生成的密钥签名。其证书的 SHA-256 指纹为

   ```
   472a034d882ed494b3a5081a9159f8f5443c66e5a0c8816157fb7b5c3b8dc27b
   ```

   （`apksigner verify --print-certs Outline-Splitter-4.0.apk`）。文件校验和见 `SHA256SUMS.txt`。

需要 Android 8.0 或更高版本。应用 ID：`io.github.outlinesplitter`。

## 使用方法

1. **选择 PDF**——“文件”“多个”或“文件夹”。每次新的选择都会追加到列表中。
2. **选择要执行的操作**——
   * “拆分整个 PDF”：选择一个书签层级。层级 1 在顶层条目（如各章）处拆分，层级 2 会进一步拆分到其子条目（如各节），依此类推。
   * “选择条目”：PDF 的书签会完整展开显示。勾选一个或多个条目；每个条目连同其子条目一起导出——每个条目一个文件，或全部合为
     一个文件（“合并为一个文件”）。
3. **可选：设置输出**——设置一个固定的默认输出文件夹；若不设置，各部分会保存在对应源文件所在的文件夹中。“每个 PDF 一个子文件夹”
   会把每个 PDF 的各部分放进各自的文件夹。
4. 点击**“立即拆分”**。第一个书签之前的页面会保存为“000 前置内容”。已有文件绝不会被覆盖——而是在文件名后追加“ (2)”。

## 功能

* **按层级拆分**或**选择条目**——见上文。
* **输入**——单个文件、多选或整个文件夹。
* **输出**——默认输出文件夹，或每个输入文件所在的文件夹，可选每个 PDF 一个子文件夹。
* **进度**——百分比、已用时间和预计剩余时间，显示在应用和通知中。
* **后台运行**——在带通知和取消按钮的前台服务中运行（在 Android 对此类服务的 6 小时限制之内）。
* **重置**和**退出**按钮。
* **11 种语言**——英语（默认）、德语、普通话（简体）、印地语、西班牙语、法语、现代标准阿拉伯语、孟加拉语、葡萄牙语、俄语和乌尔都语。
  首次启动时会出现语言选择界面；之后可在 ⋮ →“设置…”中更改语言（语言列表默认折叠）。阿拉伯语和乌尔都语从右向左显示。
* **调试日志**——每次使用生成一份详细的 .txt 日志，使用英文。安装后的前 24 小时内启用，之后仅在每次启动后的第一分钟内启用
  （可在 0 分钟到“始终”之间调整）；也可立即开启。可通过 ⋮ 菜单查看、分享或保存。日志包含文件名、步骤、耗时、设备型号和错误——
  不含 PDF 内容——只有你主动分享时才会离开设备。

## 权限

* **通知**（Android 13+）：在后台运行时显示进度——没有通知权限也能正常处理。
* **所有文件访问权限**：仅当未设置默认输出文件夹、且通过“文件”或“多个”选取文件时才需要。
* **没有联网权限。**

## 自行构建

要求：JDK 17+（已用 21 测试）、Android SDK Platform 35 和 Build-Tools 35.0.0。

```bash
echo "sdk.dir=/path/to/android-sdk" > local.properties
./gradlew assembleRelease                                   # 未签名的 release APK
./gradlew assembleRelease -PsigningDir=/path/to/keys        # 用你自己的密钥签名
```

签名文件夹中包含一个 `signing.properties` 文件：

```properties
storeFile=release.p12
storePassword=…
keyAlias=…
keyPassword=…
```

密钥和密码不属于本仓库。

## 测试

```bash
./gradlew testDebugUnitTest
```

包括拆分引擎测试（层级、选择、各部分之间的链接、表单字段、各语言的“前置内容”文件名）、控制器的完整运行，以及所有界面在
11 种语言下的截图（`app/build/screens/<语言>/`；`docs/` 中的图片即来自这里）。测试用 PDF 是合成的，可用
`python3 tools/make_test_pdf.py` 重新生成（需要 `reportlab`）。如果 Maven Central 限制 Robolectric 的下载，请设置
`ROBOLECTRIC_REPO=https://maven-central.storage-download.googleapis.com/maven2`。

## 翻译

所有文字都在 `tools/strings/*.py` 中——每条文字一个条目，11 种语言并排列出。编辑后运行

```bash
python3 tools/gen_strings.py app/src/main/res
```

它会重写所有 `values*/strings.xml`，并检查各语言使用的占位符是否一致。

## 项目结构

```
variant.properties        版本设置：应用 ID、名称、默认语言、首次启动时的语言选择界面
app/src/main/java/io/github/outlinesplitter/
  Outline.kt              读取书签（所有层级）、页面范围、拆分计划
  PartWriter.kt           写出一个部分：保留其页面、清理引用、无损缩小
  PdfOutlineSplitter.kt   处理单个 PDF（计划、文件名、进度）
  SplitController.kt      状态、模式、选择、剩余时间、对所有输入的运行
  SplitService.kt         前台服务、通知
  Storage.kt              文件/文件夹选择、输出位置
  DebugLog.kt             调试日志（时间窗口、手动模式、崩溃报告）
  AppLanguage.kt, Txt.kt  界面语言、界面之外的翻译文字
  ui/                     界面、设置、语言选择
tools/                    文字与生成器、测试 PDF 生成器
app/src/test/             测试
```

## 第三方软件

[PDFBox-Android](https://github.com/TomRoush/PdfBox-Android)（Apache License 2.0）、AndroidX / Jetpack Compose
（Apache License 2.0）。

## 许可证

[Apache License 2.0](LICENSE)
