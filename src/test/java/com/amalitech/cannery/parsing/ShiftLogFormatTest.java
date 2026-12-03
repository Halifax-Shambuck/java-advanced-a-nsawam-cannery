package com.amalitech.cannery.parsing;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.amalitech.cannery.domain.QualityHoldRun;
import com.amalitech.cannery.domain.StandardRun;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ShiftLogFormatTest {

  private final ShiftLogFormat format = new ShiftLogFormat();

  @Test
  void parsesStandardRun() {
    assertEquals(
        new StandardRun("LINE_A", "LINE_A-S5-1", 76),
        format.parse("LINE_A,LINE_A-S5-1,STANDARD,76"));
  }

  @Test
  void parsesQualityHoldRun() {
    assertEquals(
        new QualityHoldRun("LINE_A", "LINE_A-S5-11", 101),
        format.parse("LINE_A,LINE_A-S5-11,QUALITY_HOLD,101"));
  }

  @ParameterizedTest
  @ValueSource(strings = {"REWORK", "standard", "Quality_Hold", ""})
  void rejectsUnknownRunTypeInsteadOfSkippingIt(String runType) {
    MalformedRecordException rejected =
        assertThrows(
            MalformedRecordException.class,
            () -> format.parse("LINE_A,LINE_A-S1-1," + runType + ",90"));

    assertEquals(
        "unknown run type '" + runType + "' in run LINE_A-S1-1", rejected.getMessage());
  }

  @ParameterizedTest
  @ValueSource(strings = {"", "LINE_A,R1,STANDARD", "LINE_A,R1,STANDARD,10,extra"})
  void rejectsWrongNumberOfFields(String record) {
    MalformedRecordException rejected =
        assertThrows(MalformedRecordException.class, () -> format.parse(record));

    assertTrue(rejected.getMessage().startsWith("expected 4 fields but found "));
  }

  @Test
  void rejectsCaseCountThatIsNotANumber() {
    MalformedRecordException rejected =
        assertThrows(
            MalformedRecordException.class, () -> format.parse("LINE_B,LINE_B-S7-30,STANDARD,1O7"));

    assertAll(
        () -> assertTrue(rejected.getMessage().startsWith(
            "invalid record 'LINE_B,LINE_B-S7-30,STANDARD,1O7'")),
        () -> assertInstanceOf(NumberFormatException.class, rejected.getCause()));
  }

  @Test
  void rejectsNegativeCaseCount() {
    MalformedRecordException rejected =
        assertThrows(MalformedRecordException.class, () -> format.parse("LINE_A,R1,STANDARD,-3"));

    assertEquals(
        "invalid record 'LINE_A,R1,STANDARD,-3': cases must not be negative: -3",
        rejected.getMessage());
  }

  @ParameterizedTest
  @ValueSource(strings = {"LINE_A,LINE_A-S5-1,STANDARD,76", "LINE_C,LINE_C-S2-9,QUALITY_HOLD,140"})
  void formatWritesTheLineParseReads(String line) {
    assertEquals(line, format.format(format.parse(line)));
  }
}
