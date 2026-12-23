# 微信红包助手（wechat-hongbao-assistant）

Android 微信自动抢红包工具，纯 Java、零第三方依赖、零 SDK。
包名 `com.clean.hongbao`，应用名「微信红包助手」。

## 为什么用截图像素识别

新版微信对非白名单无障碍服务会隐藏窗口节点树（返回无子节点、无类名的空壳节点），
靠控件文本/ID 识别红包的路线走不通。本应用改用无障碍截图在本机内存做像素识别：

- **橙色卡片定位**：扫描聊天页截图，找红包卡片的橙色矩形簇（已领取的浅色卡片会被饱和度阈值排除），点簇中心打开红包。
- **奶油金「開」按钮定位**：弹窗出现后定位金色圆形「開」按钮的像素簇中心再点，并把真实坐标存为本机校准值，下次盲点直接用校准坐标。
- **极速模式**（默认开）：微信事件后约 80ms 截图发现卡片，点卡片后约 320–500ms 直接点「開」，点完截图验证，没拆开自动补点；可切回稳妥模式（截图确认弹窗后再点）。
- 节点识别保留作并行尝试；可选通知监听，收到微信红包通知自动跳转。
- 本机诊断：记录最近扫描结果、橙簇/红占比/金簇中心与各阶段耗时，方便定位卡在哪一步；不保存聊天内容和截图。

## 隐私与权限

- **零 `uses-permission`**：无 INTERNET、无定位、无存储、无电话/短信/通讯录/相机/麦克风，物理上无法联网外传。
- 无障碍服务只监听微信一个包（`packageNames="com.tencent.mm"`），截图只在本机内存分析、用完即销毁，不保存、不外传。
- 计数与设置只存本机 SharedPreferences。

## 构建

手工流水线：aapt2 + javac + d8 + zipalign + apksigner，零 Gradle。

前置：JDK 17、Android build-tools 34、platform android-34 的 `android.jar`。
路径默认指向 `~/workspace/tools`，可用环境变量覆盖：`JAVA_HOME` / `BUILD_TOOLS` / `ANDROID_JAR`。

签名 keystore 需自备，密码通过环境变量传入（不要把密码写进代码或提交到仓库）：

```bash
# 首次构建会自动生成 clean-hongbao.keystore（别名 clean-hongbao）
export KEYSTORE_PASS='你自己的keystore密码'
./build.sh
```

也可以手动生成 keystore：

```bash
keytool -genkeypair -v -keystore clean-hongbao.keystore -alias clean-hongbao \
  -keyalg RSA -keysize 2048 -validity 10000 \
  -dname "CN=WeChat Hongbao Assistant, O=Personal, C=CN"
```

注意：覆盖安装升级必须用同一签名；换 keystore 需先卸载旧版。
`*.keystore`、APK 与构建产物已在 `.gitignore` 中排除，切勿提交。

## 安装与使用

1. 安装 APK（自签名，系统会提示未知来源，确认安装）。
2. 开启无障碍服务（必需）：设置 → 无障碍 → 已安装的应用 → 微信红包助手（仅微信）。覆盖安装后若新增了截图等能力声明，需把服务关掉再打开才生效。
3. 通知使用权（可选）：设置 → 通知使用权 → 微信红包助手通知跳转，用于从通知自动进聊天页。
4. 打开应用确认总开关与极速模式开启，延迟默认 0.2 秒；停在群聊页即可自动识别、点卡片、点「開」。
5. 抢不到时看应用内「本机诊断」：橙簇数、红占比、金簇中心与阶段耗时能判断卡在哪一步。

锁屏/息屏时不能抢；建议先用小额红包自测。

## 平台说明

- **鸿蒙（HarmonyOS NEXT / 纯血鸿蒙）不支持**：纯血鸿蒙装不了 APK，只认原生 HAP；且华为官方 Accessibility Kit 不向普通第三方应用开放节点查询与屏幕内容读取，无障碍扩展在设置中无启用入口，独立版做不出来。
- **iOS 不支持**：iOS 沙盒禁止任何 App 模拟点击其他 App，没有安卓式的无障碍服务接口；不越狱无法独立自动抢红包，快捷指令也点不了微信内的红包卡片。

## 风险提示

自动抢红包可能违反微信使用规则，存在被限制功能甚至封号的风险，请自行权衡、后果自负。
本项目仅供学习与个人研究，请勿用于商业或破坏公平的用途。

## License

MIT，见 [LICENSE](LICENSE)。
