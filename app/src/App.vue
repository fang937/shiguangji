<script>
import { isLogin } from '@/utils/auth';
import { connectNotify } from '@/utils/socket';
import {
  checkLaunchPushPayload,
  initPushClient,
  refreshUnreadCount
} from '@/services/push';
import { checkForUpdates, checkForUpdatesThrottled } from '@/services/updater';
import { resumeCapture, stopCapture } from '@/services/capture';
import { initLocalDb, syncOutbox } from '@/services/localdb';

export default {
  onLaunch() {
    initLocalDb();
    uni.$on('auth_clearing', stopCapture);
    uni.$on('auth_ready', resumeCapture);
    // 启动自动检测后端是否有新发布的更新包（免登录即可升级）
    checkForUpdates({ manual: false });
    if (isLogin()) {
      connectNotify();
      initPushClient();
    }
  },
  onShow() {
    checkForUpdatesThrottled();
    if (!isLogin()) return;
    resumeCapture();
    connectNotify();
    initPushClient();
    checkLaunchPushPayload();
    refreshUnreadCount();
    // 联网后自动补传离线创建的待办
    syncOutbox().then((res) => {
      if (res.synced > 0) {
        uni.showToast({
          title: `已同步 ${res.synced} 条离线待办`,
          icon: 'none'
        });
      }
    });
  },
  onHide() {
    // 保留连接，后台仍可接收授权/提醒/分享推送消息
  }
};
</script>

<style>
@import './styles/theme.css';

view,
text,
input,
textarea,
button {
  box-sizing: border-box;
}

/* 适配全面屏底部安全区 */
.safe-bottom {
  padding-bottom: calc(24rpx + env(safe-area-inset-bottom));
}
</style>
