package com.smartschedule.service;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.smartschedule.entity.User;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import org.junit.jupiter.api.Test;

class ReminderServiceQuietHoursTest {

  private final ReminderService reminderService =
      new ReminderService(null, null, null, null, null);

  @Test
  void dailyNormalAndCrossMidnight() {
    User normal = new User();
    normal.setQuietMode("daily");
    normal.setQuietStart(LocalTime.of(12, 30));
    normal.setQuietEnd(LocalTime.of(14, 0));
    assertTrue(reminderService.inQuietHours(normal, LocalDateTime.of(2026, 12, 27, 13, 0)));
    assertFalse(reminderService.inQuietHours(normal, LocalDateTime.of(2026, 12, 27, 14, 0)));

    User overnight = new User();
    overnight.setQuietMode("daily");
    overnight.setQuietStart(LocalTime.of(23, 0));
    overnight.setQuietEnd(LocalTime.of(7, 0));
    assertTrue(reminderService.inQuietHours(overnight, LocalDateTime.of(2026, 12, 27, 23, 30)));
    assertTrue(reminderService.inQuietHours(overnight, LocalDateTime.of(2026, 12, 28, 6, 59)));
    assertFalse(reminderService.inQuietHours(overnight, LocalDateTime.of(2026, 12, 28, 7, 0)));
  }

  @Test
  void singleDayModeIncludingOvernightExtension() {
    User user = new User();
    user.setQuietMode("single_day");
    user.setQuietStartDate(LocalDate.of(2026, 12, 28));
    user.setQuietStart(LocalTime.of(9, 0));
    user.setQuietEnd(LocalTime.of(12, 0));

    assertFalse(reminderService.inQuietHours(user, LocalDateTime.of(2026, 12, 27, 10, 0)));
    assertTrue(reminderService.inQuietHours(user, LocalDateTime.of(2026, 12, 28, 10, 0)));
    assertFalse(reminderService.inQuietHours(user, LocalDateTime.of(2026, 12, 28, 12, 0)));
    assertFalse(reminderService.inQuietHours(user, LocalDateTime.of(2026, 12, 29, 10, 0)));

    User overnightSingle = new User();
    overnightSingle.setQuietMode("single_day");
    overnightSingle.setQuietStartDate(LocalDate.of(2026, 12, 28));
    overnightSingle.setQuietStart(LocalTime.of(23, 0));
    overnightSingle.setQuietEnd(LocalTime.of(7, 0));
    assertTrue(reminderService.inQuietHours(overnightSingle, LocalDateTime.of(2026, 12, 28, 23, 30)));
    assertTrue(reminderService.inQuietHours(overnightSingle, LocalDateTime.of(2026, 12, 29, 6, 30)));
    assertFalse(reminderService.inQuietHours(overnightSingle, LocalDateTime.of(2026, 12, 29, 7, 0)));
  }

  @Test
  void multiDayContinuousMode() {
    User user = new User();
    user.setQuietMode("multi_day_continuous");
    user.setQuietStartDate(LocalDate.of(2026, 12, 28));
    user.setQuietEndDate(LocalDate.of(2026, 12, 30));
    user.setQuietStart(LocalTime.of(18, 0));
    user.setQuietEnd(LocalTime.of(8, 0));

    assertFalse(reminderService.inQuietHours(user, LocalDateTime.of(2026, 12, 28, 17, 59)));
    assertTrue(reminderService.inQuietHours(user, LocalDateTime.of(2026, 12, 28, 18, 0)));
    assertTrue(reminderService.inQuietHours(user, LocalDateTime.of(2026, 12, 29, 12, 0)));
    assertTrue(reminderService.inQuietHours(user, LocalDateTime.of(2026, 12, 30, 7, 59)));
    assertFalse(reminderService.inQuietHours(user, LocalDateTime.of(2026, 12, 30, 8, 0)));
  }

  @Test
  void multiDayDailyMode() {
    User user = new User();
    user.setQuietMode("multi_day_daily");
    user.setQuietStartDate(LocalDate.of(2026, 12, 28));
    user.setQuietEndDate(LocalDate.of(2026, 12, 30));
    user.setQuietStart(LocalTime.of(13, 0));
    user.setQuietEnd(LocalTime.of(15, 0));

    assertFalse(reminderService.inQuietHours(user, LocalDateTime.of(2026, 12, 27, 14, 0)));
    assertTrue(reminderService.inQuietHours(user, LocalDateTime.of(2026, 12, 28, 14, 0)));
    assertFalse(reminderService.inQuietHours(user, LocalDateTime.of(2026, 12, 28, 16, 0)));
    assertTrue(reminderService.inQuietHours(user, LocalDateTime.of(2026, 12, 29, 13, 0)));
    assertFalse(reminderService.inQuietHours(user, LocalDateTime.of(2026, 12, 31, 14, 0)));
  }
}
