# PigBun · 把图标包成小猪

在手机上把喜欢的图片做成**可安装的 Android 图标包（APK）**：选图 → 配给 App → 一键生成、签名、安装。全程本地完成，图片不上传、不联网、不需要电脑。

主要面向 OPPO / realme（ColorOS）桌面，同时兼容 Nova、Lawnchair 等第三方桌面。

> 与 OPPO / realme 官方无关，ColorOS 是其商标。本项目只是利用系统桌面「第三方图标包」这一公开入口。

## 截图

<!--
  截图位：把 5 张图按下面的文件名放进 docs/screenshots/ 即可，不用改这段。
  文件名与顺序说明见 docs/screenshots/说明.md
-->
<p align="center">
  <img src="docs/screenshots/1-images.png" width="190" alt="图片页">
  <img src="docs/screenshots/2-assign.png" width="190" alt="配图页">
  <img src="docs/screenshots/3-build.png" width="190" alt="生成页">
  <img src="docs/screenshots/4-pack-page.png" width="190" alt="图标包说明页">
  <img src="docs/screenshots/5-home.png" width="190" alt="桌面效果">
</p>

---

## 功能

- **批量导入**：一次选多张图（JPG / PNG / WEBP），App 内统一管理图池。
- **按 App 配图**：只配想换的那几个，其余 App 保持系统图标。
- **生成标准 APK**：512 个图标槽位，按配图生成 `appfilter`，重打包 + 本地签名，直接装。
- **多个图标包共存**：每次生成都带唯一包名（时间戳），手机上可以同时装好几套，切换不用卸载。
- **电脑图标（附带）**：把图片批量转成 Windows `.ico`，以及整套多状态鼠标指针包（含 `install.inf`）。
- **无网络权限**：没有 `INTERNET`，不采集、不上报。

## 三步用起来

1. **图片**页导入图片。
2. **配图**页点某个 App，选一张图；也可以先「自动分配」再逐个调整。
3. **生成**页填包名 / 作者，点「一键生成」→ 立即安装或导出 APK。

## 在 ColorOS 上应用

- 单个图标：桌面长按任意图标 →「编辑」→ 点「APP 当前图标」→ 展开图标包分组 → 选包里的图标。
- 整套替换：长按桌面空白 →「图标」→ 选「我的图标包」。
- Nova / Lawnchair：设置 →「图标包」→ 选对应包。

## 生成出来的图标包是什么

一个自己签名的普通 APK，只有资源、没有业务代码：

```
AndroidManifest.xml      package=com.iconpack.studio.pXXXXXXXX（8 位 36 进制时间戳）
res/drawable-nodpi/      ic_000..ic_511.png + icon.png（包图标）
res/xml/appfilter.xml    ComponentInfo{包名/类名} → ic_xxx
assets/pack_info.txt     包名 / 作者 / 说明 / 数量 / 生成器
```

打开图标包会看到一个说明页：包图标、图标数、作者、包里的图标墙，以及「怎么用」。

## 已知限制

- 单个包最多 **512** 个图标；包名最长 16 字。
- `appfilter` 精确匹配「桌面启动 Activity」，个别 App 若桌面用的是另一个 Activity，可能不生效。
- ColorOS 12 及更早（如 Reno7）对第三方 APK 图标包支持不完整，只有 `.theme` 勉强可用且有试用倒计时；ColorOS 13+ / 16 实测正常。
- 微信等应用把下载到的 `.apk` 存成 `.apk.1`，需要先改名。
- 生成的包用的是 App 内置的自签证书，**仅供自用 / 小范围分发**，不要指望它上架应用商店。

## 从源码构建

不需要 Android Studio，也不需要 Gradle。构建脚本直接调命令行工具：

```
aapt2 → javac → d8 → 合并 dex → zipalign → apksigner
```

### 前置

- Windows + PowerShell 7（`pwsh`）
- JDK 17+，并设置 `JAVA_HOME`
- Android SDK 里的这些东西，按下面结构放进 `_toolchain/`：

```
_toolchain/
  bt/android-14/        build-tools 34：aapt2.exe、zipalign.exe、apksigner.bat
  bt37/android-37.0/    build-tools 37：d8.bat（34 的 d8 处理内部类会 NPE）
  plat/android-34-ext12/android.jar
  libs/apksig.jar
```

> 版本号不同的 build-tools 也能用，改 `build-app.ps1` / `build-template.ps1` 顶部的路径变量即可。

### 构建

```powershell
# 只在改过 pack_template/ 时需要，产出 app/assets/iconpack_template.apk
pwsh -NoProfile -File .\build-template.ps1

# 产出 dist/PigBun-<versionName>.apk
pwsh -NoProfile -File .\build-app.ps1
```

### 签名密钥

- 首次构建会随机生成一个口令，写到本地 `signing-pass.txt`，并用它创建 `signing.p12`（`CN=PigBun`）。
- 也可以用环境变量指定：`$env:PIGBUN_KEYPASS = "..."`。
- 这两个文件都在 `.gitignore` 里，**不要提交**。别人 clone 后各自生成自己的密钥即可 —— 用别人的密钥签出来的包，无法覆盖安装你已经发布的版本。
- 换密钥意味着老用户必须卸载重装、数据清空。

## 目录结构

```
app/                        主 App 源码
  java/com/iconpack/studio/
    MainActivity.java       三页 UI + 导入 + 配图 + 生成/安装/导出
    PackBuilder.java        模板注入 → appfilter → arsc 改名 → 重打包 → 签名
    Zip.java                手写 ZIP 写入（resources.arsc 4 字节对齐）
    ArscTitle.java          resources.arsc 字符串原位替换
    PackagePatcher.java     原地改写二进制 XML / arsc 里的包名
    IconRenderer.java       图标渲染（居中裁切 + 圆角/圆形蒙版）
    DeskWorkspace.java      电脑图标 / 指针工作台
    IcoWriter.java          .ico / .cur 写入
    CursorSpec.java         Windows 15 种指针状态
  res/                      布局 / 配色 / 形状 / 自适应图标
  assets/                   图标包模板（构建产物）+ 运行时签名材料
pack_template/              图标包模板工程（只有资源 + 说明页）
build-template.ps1          构建模板 APK
build-app.ps1               构建主 App APK
make-steamer-icons.ps1      从一张原图重出全套 App 图标（各 dpi + 自适应前景）
docs/                       设计稿、文案对照、UI 审计记录
```

## 版本与发布

- 公开版本从 **1.0.0** 开始，`versionCode = 100`（1.0.1 → 101，以此类推）。
- `0.x` / `6.x` 属于开发期自测版本，不对应公开 release。
- 发布流程：改 `AndroidManifest.xml` 的 `versionName` / `versionCode` → 跑两次构建 → 在 GitHub Releases 上传 `dist/PigBun-<ver>.apk` 并附 SHA-256。
- 签名证书为 `CN=PigBun, O=Personal, C=CN`，从 1.0.10 起生效。1.0.0–1.0.9 的开发期自测包用的是旧证书（`CN=IconPackStudio`），那批包升级到 1.0.10 需要先卸载；从 1.0.10 之后同证书可正常覆盖升级。

## 隐私

App 不申请网络权限，所有图片只存在应用私有目录；导出文件写到 `Download/PigBun`（效果图在 `Pictures/PigBun`）。卸载 App 会一并删除导入的图片。

## 免责声明

- 本项目与 OPPO / realme / Google 无任何关联，ColorOS、Android 等名称归各自权利人所有。
- `.theme` 导出走的是非公开格式，系统升级后可能失效，风险自负。
- 你导入的图片版权由你自己负责；请勿用生成的图标包分发他人享有版权的素材。

## 许可

代码以 [MIT](LICENSE) 许可发布。仓库内的图标插画（`app/res/mipmap-*`、`app/res/drawable/ic_launcher_*`）随项目一并提供，可自由使用。

## 反馈

请提 [Issue](https://github.com/onlycwy11/PigBun/issues)。附上机型、ColorOS 版本、操作步骤，以及 App 内「反馈 → 复制诊断信息」的内容，能省很多来回。

## 版本记录

| 版本 | 说明 |
|---|---|
| 1.0.10 | 原图自带透明通道时自动跳过「去白底」；签名证书更正为 `CN=PigBun`（此前误为 `CN=IconPackStudio`）。 |
| 1.0.9 | 「去白底」改为从图像边缘做连通填充，浅色插画不再整体发虚、浅色块不再被吃掉。 |
| 1.0.8 | 导出 ZIP 的文件名补通用标志位 EFS，解压后中文名不再乱码。 |
| 1.0.7 | 导出包改为单文件夹收纳，解压不再散落；一键安装脚本改为真正刷新指针（`SPI_SETCURSORS`）。 |
| 1.0.6 | 指针 / 图标导出包附带一键安装与还原脚本（`.cmd` + 带 BOM 的 `.ps1`）。 |
| 1.0.5 | 指针选图改为缩略图网格；长按指针格打开样式设置（形状 / 底色 / 边距 / 去白底）。 |
| 1.0.4 | App 图标改为自适应图标（前景 2/3 + 透明底），去掉全部垫色。 |
| 1.0.0–1.0.3 | 首个公开版本及其图标比例微调。 |
| 6.3 及更早 | 开发期自测版，未公开发布。 |
