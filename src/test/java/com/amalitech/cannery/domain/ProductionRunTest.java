package com.amalitech.cannery.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class ProductionRunTest {

  @Test
  void holdNoteNamesCasesLineAndRun() {
    QualityHoldRun held = new QualityHoldRun("LINE_A", "LINE_A-S5-11", 101);

    assertEquals("Held: 101 cases on LINE_A, run LINE_A-S5-11", held.holdNote());
  }

  @Test
  void zeroCasesIsAValidRun() {
    assertEquals(0, new StandardRun("LINE_A", "LINE_A-S1-1", 0).cases());
  }

  @ParameterizedTest
  @CsvSource({
    "'', LINE_A-S1-1, 10, line id must not be blank",
    "'  ', LINE_A-S1-1, 10, line id must not be blank",
    "LINE_A, '', 10, run id must not be blank",
    "LINE_A, LINE_A-S1-1, -1, cases must not be negative: -1"
  })
  void standardRunRejectsInvalidFields(String lineId, String runId, long cases, String message) {
    IllegalArgumentException invalid =
        assertThrows(IllegalArgumentException.class, () -> new StandardRun(lineId, runId, cases));

    assertEquals(message, invalid.getMessage());
  }

  @Test
  void qualityHoldRunRejectsNegativeCases() {
    IllegalArgumentException invalid =
        assertThrows(IllegalArgumentException.class, () -> new QualityHoldRun("LINE_A", "R1", -5));

    assertEquals("cases must not be negative: -5", invalid.getMessage());
  }

  @Test
  void qualityHoldRunRejectsMissingLineId() {
    IllegalArgumentException invalid =
        assertThrows(IllegalArgumentException.class, () -> new QualityHoldRun(null, "R1", 5));

    assertEquals("line id must not be blank", invalid.getMessage());
  }
}
