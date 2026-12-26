import { http } from '@/utils/request';

export const updateApi = {
  /** 检查是否有可更新的新版本（免登录） */
  check: (platform, versionCode) =>
    http.get(
      '/app/version/check',
      { platform, versionCode },
      { showError: false }
    )
};
