/* Copyright 2026 CAN Talk contributors. SPDX-License-Identifier: Apache-2.0 */
package com.google.android.accessibility.brailleime.input;

import static org.junit.Assert.assertEquals;
import static org.robolectric.Shadows.shadowOf;

import android.content.Context;
import android.os.Looper;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import com.google.android.accessibility.braille.common.BrailleUserPreferences;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

/** Tests the time that a dot of the braille keyboard is pressed before it counts as held. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class DotHoldDelayTest {
  private final Context context = RuntimeEnvironment.getApplication();
  private final List<Integer> results = new ArrayList<>();

  private MultitouchHandler handler(long delay) {
    MultitouchHandler handler =
        new MultitouchHandler(
            context.getResources(),
            new MultitouchHandler.HoldRecognizer() {
              @Override
              public boolean isCalibrationHoldRecognized(int pointersHeldCount) {
                return false;
              }

              @Override
              public boolean isHoldRecognized(int pointersHeldCount) {
                return true;
              }
            },
            result -> {
              result.ifPresent(value -> results.add(value.type));
              return true;
            });
    handler.setHoldDelayMillis(delay);
    return handler;
  }

  private static void touch(MultitouchHandler handler, int action) {
    long now = SystemClock.uptimeMillis();
    handler.onTouchEvent(MotionEvent.obtain(now, now, action, 100, 100, 0));
  }

  private static void pass(long millis) {
    shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(millis));
  }

  private void checkHeldAfter(long setting, long expected) {
    results.clear();
    MultitouchHandler handler = handler(setting);
    touch(handler, MotionEvent.ACTION_DOWN);
    pass(expected - 10);
    assertEquals(List.of(), results);
    pass(20);
    assertEquals(List.of(MultitouchResult.TYPE_HOLD), results);
    touch(handler, MotionEvent.ACTION_UP);
    assertEquals("A held dot is not typed", List.of(MultitouchResult.TYPE_HOLD), results);
  }

  @Test
  public void dotIsHeldAfterTheChosenTime() {
    checkHeldAfter(250, 250);
    checkHeldAfter(1000, 1000);
  }

  @Test
  public void zeroFollowsTheSystem() {
    checkHeldAfter(0, ViewConfiguration.getLongPressTimeout());
  }

  @Test
  public void dotReleasedBeforeTheChosenTimeIsTyped() {
    MultitouchHandler handler = handler(1000);
    touch(handler, MotionEvent.ACTION_DOWN);
    pass(900);
    touch(handler, MotionEvent.ACTION_UP);
    assertEquals(List.of(MultitouchResult.TYPE_TAP), results);
  }

  @Test
  public void storedValuesAreLimitedToTheOfferedRange() {
    String[][] cases = {{"0", "0"}, {"300", "300"}, {"10", "250"}, {"99999", "1500"}, {"x", "0"}, {"-5", "0"}};
    assertEquals(0, BrailleUserPreferences.readDotHoldDelayMs(context));
    for (String[] value : cases) {
      BrailleUserPreferences.getSharedPreferences(
              context, BrailleUserPreferences.BRAILLE_SHARED_PREFS_FILENAME)
          .edit().putString("pref_brailleime_dot_hold_delay", value[0]).commit();
      assertEquals(
          Integer.parseInt(value[1]), BrailleUserPreferences.readDotHoldDelayMs(context));
    }
  }
}
