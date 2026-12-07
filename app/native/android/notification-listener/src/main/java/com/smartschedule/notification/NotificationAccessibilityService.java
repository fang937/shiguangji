package com.smartschedule.notification;

import android.accessibilityservice.AccessibilityService;
import android.app.Notification;
import android.content.Intent;
import android.os.Bundle;
import android.os.Parcelable;
import android.view.accessibility.AccessibilityEvent;
import java.util.HashSet;
import java.util.Set;

/**
 * 无障碍通知读取服务：仅监听通知栏事件，不读取页面内容（canRetrieveWindowContent=false）。
 *
 * <p>抓到的通知通过本地广播 ACTION_NOTIFICATION 抛出，由 JS 桥接层订阅后交给应用内 capture 链路处理（AI 解析 → 置信度分流 → 入库 / 用户确认）。
 *
 * <p>隐私约束：
 *
 * <ul>
 *   <li>只读取标题、正文、包名，不读取聊天记录等其它数据；
 *   <li>应用级白名单由 JS 侧过滤，服务本身不落盘；
 *   <li>用户可在系统设置中随时关闭服务。
 * </ul>
 */
public class NotificationAccessibilityService extends AccessibilityService {

  public static final String ACTION_NOTIFICATION = "com.smartschedule.NOTIFICATION";
  public static final String EXTRA_PACKAGE = "packageName";
  public static final String EXTRA_TITLE = "title";
  public static final String EXTRA_CONTENT = "content";
  public static final String EXTRA_TIME = "time";

  private static final String SELF_PACKAGE = "com.smartschedule.app";
  private static final int MAX_TEXT_LENGTH = 300;

  private final Set<String> seenKeys = new HashSet<>();

  @Override
  public void onAccessibilityEvent(AccessibilityEvent event) {
    if (event == null
        || event.getEventType() != AccessibilityEvent.TYPE_NOTIFICATION_STATE_CHANGED) {
      return;
    }
    Parcelable parcelable = event.getParcelableData();
    if (!(parcelable instanceof Notification)) {
      return;
    }
    CharSequence pkg = event.getPackageName();
    if (pkg == null) {
      return;
    }
    String packageName = pkg.toString();
    if (SELF_PACKAGE.equals(packageName)) {
      return;
    }
    Notification notification = (Notification) parcelable;
    Bundle extras = notification.extras;
    if (extras == null) {
      return;
    }
    String title = text(extras.getCharSequence(Notification.EXTRA_TITLE));
    String content = text(extras.getCharSequence(Notification.EXTRA_TEXT));
    if (content.isEmpty() && title.isEmpty()) {
      return;
    }
    // 同一通知多次回调时去重（标题+正文+分钟级时间）
    String key =
        packageName + "|" + title + "|" + content + "|" + (System.currentTimeMillis() / 60000L);
    synchronized (seenKeys) {
      if (seenKeys.contains(key)) {
        return;
      }
      if (seenKeys.size() > 200) {
        seenKeys.clear();
      }
      seenKeys.add(key);
    }

    Intent intent = new Intent(ACTION_NOTIFICATION);
    intent.setPackage(getPackageName());
    intent.putExtra(EXTRA_PACKAGE, packageName);
    intent.putExtra(EXTRA_TITLE, title);
    intent.putExtra(EXTRA_CONTENT, content);
    intent.putExtra(EXTRA_TIME, System.currentTimeMillis());
    sendBroadcast(intent);
  }

  @Override
  public void onInterrupt() {
    // 用户或系统中断服务时无需额外处理，JS 侧可检测连接状态
  }

  private String text(CharSequence value) {
    if (value == null) {
      return "";
    }
    String result = value.toString().trim();
    return result.length() > MAX_TEXT_LENGTH ? result.substring(0, MAX_TEXT_LENGTH) : result;
  }
}
