# Android 无障碍通知读取模块

用于实现 PRD 2.1「通知抓取」：通过官方无障碍服务读取通知栏标题与正文，交给 APP 内
`services/capture.js` 完成 AI 解析、置信度分流与待办入库。**不逆向破解任何第三方应用。**

## 目录结构

```
notification-listener/
├── build.gradle                       # Android Library 构建脚本（AGP 8.x）
└── src/main/
    ├── AndroidManifest.xml            # 声明 AccessibilityService
    ├── java/com/smartschedule/notification/
    │   └── NotificationAccessibilityService.java
    └── res/
        ├── values/strings.xml
        └── xml/notification_service_config.xml
```

## 关键设计

- `android:accessibilityEventTypes="typeNotificationStateChanged"`：只接收通知栏事件；
- `android:canRetrieveWindowContent="false"`：**不读取页面内容**，降低隐私风险；
- 服务内做 1 分钟窗口去重，避免同一通知多次回调；
- 通过应用内广播 `com.smartschedule.NOTIFICATION` 抛出 `{packageName, title, content, time}`，
  由 JS 桥接层订阅后进入抓取链路。

## 构建与集成

> 当前开发机没有 Android SDK，本模块源码未在本仓库内编译；以下步骤需在具备
> Android Studio + HBuilderX 的机器上执行。

### 1. 编译 AAR

```bash
# Android Studio 新建 Library Module，导入本目录源码
./gradlew :notification-listener:assembleRelease
# 产物：notification-listener/build/outputs/aar/notification-listener-release.aar
```

### 2. 做 JS 桥接（UniModule）

DCloud 原生插件需要一层 `UniModule` 包装，才能被 `uni.requireNativePlugin` 调用：

```java
package com.smartschedule.notification;

import io.dcloud.feature.uniapp.common.UniModule;
import io.dcloud.feature.uniapp.annotation.UniJSMethod;
import io.dcloud.feature.uniapp.bridge.UniJSCallback;

public class NotificationModule extends UniModule {
    private BroadcastReceiver receiver;

    @UniJSMethod(uiThread = true)
    public void startListening(UniJSCallback callback) {
        receiver = new BroadcastReceiver() {
            @Override public void onReceive(Context context, Intent intent) {
                Map<String, Object> data = new HashMap<>();
                data.put("pkg", intent.getStringExtra(NotificationAccessibilityService.EXTRA_PACKAGE));
                data.put("title", intent.getStringExtra(NotificationAccessibilityService.EXTRA_TITLE));
                data.put("content", intent.getStringExtra(NotificationAccessibilityService.EXTRA_CONTENT));
                data.put("time", intent.getLongExtra(NotificationAccessibilityService.EXTRA_TIME, 0));
                callback.invoke(data);
            }
        };
        mUniSDKInstance.getContext().registerReceiver(receiver,
                new IntentFilter(NotificationAccessibilityService.ACTION_NOTIFICATION),
                Context.RECEIVER_NOT_EXPORTED);
    }

    @UniJSMethod(uiThread = true)
    public void stopListening() {
        if (receiver != null) {
            mUniSDKInstance.getContext().unregisterReceiver(receiver);
            receiver = null;
        }
    }
}
```

桥接类需在插件 `package.json` 中注册（`nativePlugins` / `uni_modules` 二选一，按 HBuilderX 版本）：

```json
{
  "name": "notification-listener",
  "id": "notification-listener",
  "version": "1.0.0",
  "description": "Android 无障碍通知读取",
  "android": {
    "plugins": [
      { "type": "module", "name": "NotificationModule", "class": "com.smartschedule.notification.NotificationModule" }
    ],
    "dependencies": ["notification-listener-release.aar"]
  }
}
```

### 3. 集成到 uni-app 工程

1. 将 AAR 与插件描述放到 `app/nativeplugins/notification-listener/`；
2. `app/src/manifest.json` → `app-plus.nativePlugins` 增加该插件（HBuilderX 可视化界面亦可）；
3. **必须使用自定义基座/云打包**，标准基座不包含原生插件；
4. 首次运行引导用户到「设置 → 无障碍 → 智能行程通知读取」开启服务；
5. 应用内「抓取授权」页控制的是应用级白名单，关闭开关后 JS 侧直接丢弃通知。

### 4. JS 契约（已实现，无需改动页面）

```js
const plugin = uni.requireNativePlugin('notification-listener');
plugin.startListening((notice) => {
  // notice = { pkg, title, content, time }
});
plugin.stopListening();
```

`app/src/services/notification.js` 会自动尝试加载该插件；未集成时自动退化为
「模拟通知」模式，H5 演示不受影响。

## 合规与上架注意

- 应用商店需在隐私政策中明确说明「无障碍服务用于读取通知生成待办」，并提供关闭入口；
- 首次开启前展示用途说明与风险提示（PRD 九-1）；
- 不采集通知全文，仅上传应用名 + 标题 + 60 字摘要（见 `POST /api/notification/read`）；
- 用户可一键撤回全部授权并清空历史记录（`DELETE /api/notification/records`）。
