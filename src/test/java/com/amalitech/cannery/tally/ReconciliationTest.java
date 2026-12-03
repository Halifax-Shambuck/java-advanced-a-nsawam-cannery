package com.amalitech.cannery.tally;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.amalitech.cannery.io.LogLocation;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class ReconciliationTest {

  private static final Path LOG_A = Path.of("data", "LINE_A_shift01.log");
  private static final Path LOG_B = Path.of("data", "LINE_B_shift07.log");

  @Test
  void everyRecordCountedAndNoneRejectedIsClean() {
    Reconciliation reconciliation = new Reconciliation(10, 9, 1, List.of());

    assertAll(
        () -> assertTrue(reconciliation.reconciles()),
        () -> assertTrue(reconciliation.isClean()));
  }

  @Test
  void rejectedRecordsStillReconcileButAreNotClean() {
    Reconciliation reconciliation = new Reconciliation(10, 8, 1, List.of(rejectedAt(LOG_A, 4)));

    assertAll(
        () -> assertTrue(reconciliation.reconciles()),
        () -> assertFalse(reconciliation.isClean()),
        () -> assertEquals(1, reconciliation.rejectedCount()));
  }

  @ParameterizedTest
  @CsvSource({"11, 9, 1", "9, 9, 1", "10, 10, 1"})
  void countsThatDoNotAddUpDoNotReconcile(long read, long standard, long held) {
    Reconciliation reconciliation = new Reconciliation(read, standard, held, List.of());

    assertAll(
        () -> assertFalse(reconciliation.reconciles()),
        () -> assertFalse(reconciliation.isClean()));
  }

  @Test
  void rejectionsAreListedInFileThenLineOrder() {
    RejectedRecord laterFileLine2 = rejectedAt(LOG_B, 2);
    RejectedRecord firstFileLine30 = rejectedAt(LOG_A, 30);
    RejectedRecord firstFileLine4 = rejectedAt(LOG_A, 4);

    Reconciliation reconciliation = new Reconciliation(
        3, 0, 0, List.of(laterFileLine2, firstFileLine30, firstFileLine4));

    assertEquals(
        List.of(firstFileLine4, firstFileLine30, laterFileLine2),
        reconciliation.rejectedRecords());
  }

  @Test
  void rejectedRecordShowsFileLineAndReason() {
    assertEquals(
        LOG_B + ":30: bad number", new RejectedRecord(new LogLocation(LOG_B, 30), "bad number")
            .toString());
  }

  private static RejectedRecord rejectedAt(Path log, int lineNumber) {
    return new RejectedRecord(new LogLocation(log, lineNumber), "reason " + lineNumber);
  }
}
