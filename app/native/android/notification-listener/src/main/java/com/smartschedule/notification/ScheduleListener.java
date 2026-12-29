package com.smartschedule.notification;

import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import java.util.function.Consumer;

/** Only forward new events for the current opt-in list. No replay or disk storage. */
public final class ScheduleListener extends NotificationListenerService {
  private static volatile boolean connected;
  private static volatile Consumer<StatusBarNotification> receiver;
  private static volatile String allowed = "";

  public static boolean isConnected() {
    return connected;
  }

  public static boolean subscribe(String packages, Consumer<StatusBarNotification> callback) {
    receiver = null;
    allowed = packages;
    if (!connected || callback == null) return false;
    receiver = callback;
    return true;
  }

  public static void unsubscribe() {
    receiver = null;
    allowed = "";
  }

  @Override public void onListenerConnected() {
    connected = true;
  }

  @Override public void onListenerDisconnected() {
    connected = false;
    unsubscribe();
  }

  @Override public void onDestroy() {
    onListenerDisconnected();
    super.onDestroy();
  }

  @Override public void onNotificationPosted(StatusBarNotification notice) {
    Consumer<StatusBarNotification> target = receiver;
    if (!connected || target == null || notice == null || notice.isOngoing()) return;
    if (!allowed.contains("|" + notice.getPackageName() + "|")) return;
    try {
      target.accept(notice);
    } catch (RuntimeException staleRuntime) {
      unsubscribe();
    }
  }
}
