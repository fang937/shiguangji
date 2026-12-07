package com.smartschedule.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.smartschedule.common.Constants;
import com.smartschedule.entity.GrantRecord;
import com.smartschedule.entity.ShareRecord;
import com.smartschedule.mapper.GrantRecordMapper;
import com.smartschedule.mapper.ShareRecordMapper;
import java.time.LocalDateTime;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

/** 到期回收任务：临时共享授权、分享链接到期后自动失效，无需用户手动操作。 */
@Slf4j
@Service
public class ExpiryService {

  private final GrantRecordMapper grantRecordMapper;
  private final ShareRecordMapper shareRecordMapper;

  public ExpiryService(GrantRecordMapper grantRecordMapper, ShareRecordMapper shareRecordMapper) {
    this.grantRecordMapper = grantRecordMapper;
    this.shareRecordMapper = shareRecordMapper;
  }

  @Scheduled(
      fixedDelayString = "${smart-schedule.expiry.scan-interval-millis:300000}",
      initialDelay = 30000)
  public void scan() {
    LocalDateTime now = LocalDateTime.now();

    GrantRecord expiredGrant = new GrantRecord();
    expiredGrant.setStatus(Constants.GRANT_EXPIRED);
    int grants =
        grantRecordMapper.update(
            expiredGrant,
            Wrappers.<GrantRecord>lambdaUpdate()
                .eq(GrantRecord::getStatus, Constants.GRANT_ACTIVE)
                .isNotNull(GrantRecord::getExpireTime)
                .lt(GrantRecord::getExpireTime, now));

    ShareRecord invalidShare = new ShareRecord();
    invalidShare.setStatus(Constants.SHARE_INVALID);
    int shares =
        shareRecordMapper.update(
            invalidShare,
            Wrappers.<ShareRecord>lambdaUpdate()
                .eq(ShareRecord::getStatus, Constants.SHARE_ACTIVE)
                .isNotNull(ShareRecord::getExpireTime)
                .lt(ShareRecord::getExpireTime, now));

    if (grants > 0 || shares > 0) {
      log.info("到期回收：授权 {} 条，分享链接 {} 条", grants, shares);
    }
  }
}
