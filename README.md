# AdbTile

A Quick Settings tile for wireless ADB on Xiaomi phones hosting a personal hotspot. The UI is in Simplified Chinese.

## Test environment

**Xiaomi 15 Pro · HyperOS 4 (Android 17)**

Wireless ADB over TLS was tested on the phone's own hotspot with USB disconnected. Remembered hotspot consent and fixed port 5555 still need on-device verification.

## Set up

1. Install the APK, enable **无线 ADB** in LSPosed and select **System Framework** and **Settings**. Reboot after installing or updating the hooks.
2. Add the tile through Control Center or the app. Long-press the tile to open the module.
3. In **系统配对 · TLS**, enable **始终允许本机热点** and confirm **记住授权** once. Start your phone hotspot, unlock and tap the tile. For hotspot-only operation, disconnect the phone from upstream Wi-Fi.
4. Connect the computer to the phone hotspot. For a new computer, open **打开系统无线调试** and pair using the code shown by Android. The pairing port differs from the connection port.

```sh
adb pair HOST:PAIRING_PORT
adb connect HOST:CONNECTION_PORT
adb devices
```

Use the hotspot gateway as HOST. Check the current connection port on the tile or run `adb mdns services`. Tap again to stop. If authorization is pending, open the system wireless debugging page to allow a single session.

## Consent and compatibility

Remembering consent saves a local preference. A signed tile request from the unlocked owner can authorize one synthetic local hotspot prompt within five seconds. Ordinary Wi-Fi keeps its system authorization flow. The module does not add the synthetic network to Android's trusted networks. Computer pairing remains managed by Android. Disable the option to revoke future consent and stop the current session separately.

The optional **固定端口 · 5555** mode requires root access through KernelSU and USB debugging. It restarts adbd and may interrupt USB connections. Traditional TCP ADB is unencrypted and may listen on multiple interfaces. Use it only on trusted networks and switch it off after use. Close the active mode before switching.

## Local build

Use Windows, PowerShell 7.4+, a JDK (tested with 11), and these dependencies relative to the repository root.

| Directory or file | Contents |
| --- | --- |
| sdk/android-14/ | Android SDK Build Tools 34.0.0 for Windows |
| sdk/android-34/android.jar | Android SDK Platform 34 |
| sdk/xposed.jar | [Xposed API 82](https://api.xposed.info/de/robv/android/xposed/api/82/api-82.jar), compile only |

Run `./build.ps1` to execute consent tests, compile, sign and verify `AdbTile.apk`. The script creates a local signing key under the current user's .android directory, protects its password using Windows DPAPI and embeds the signing certificate digest in the build. Keep the same key for updates. Independently signed APKs cannot update an existing installation signed by another key.

<details>
<summary>简体中文使用说明</summary>

## 测试环境

**小米 15 Pro · 澎湃 OS 4（HyperOS 4，Android 17）**

已实测手机自开热点、拔掉 USB 后通过 TLS 连接无线 ADB。记住热点授权和固定 5555 端口模式仍待实机验证。

## 小米热点无线调试

安装后在 LSPosed 勾选「系统框架」和「设置」，重启手机。更新模块后也需重启。打开「无线 ADB」添加控制中心磁贴，长按磁贴可返回设置。

- 选择「系统配对 · TLS」，开启「始终允许本机热点」，点一次「记住授权」。
- 手机开启热点、断开上游 Wi-Fi，解锁后点击磁贴。电脑连接手机热点。已配对的电脑用磁贴显示的地址和端口连接。
- 新电脑仍需打开系统无线调试页，使用系统配对码完成配对。配对端口和连接端口不同，重新开启后连接端口可能变化。
- 关闭「始终允许本机热点」可撤销今后的自动授权。当前会话请再点磁贴关闭。
- 如显示等待授权，可从模块进入系统无线调试页，选择「仅本次允许」。
- 固定 5555 模式需要单独授予 Root，传输未加密，可能监听多个网络接口，请用完关闭。

</details>
