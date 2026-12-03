package com.amalitech.cannery.tally;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.amalitech.cannery.io.LogOpener;
import com.amalitech.cannery.io.TrackedLogOpener;
import com.amalitech.cannery.parsing.ShiftLogFormat;
import com.amalitech.cannery.testsupport.SampleLogs;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ShiftLogReaderTest {

  @TempDir Path logDirectory;

  @Mock LogOpener failingOpener;

  private final TrackedLogOpener trackedOpener = new TrackedLogOpener();
  private final ProductionTally tally = new ProductionTally();

  @Test
  void readsEveryLineIntoTheTally() throws IOException {
    Path log = SampleLogs.write(logDirectory, "LINE_A_shift01.log",
        "LINE_A,R1,STANDARD,70", "LINE_A,R2,QUALITY_HOLD,30", "LINE_A,R3,STANDARD,5");

    reader(trackedOpener).readInto(log, tally);

    TallyResult result = tally.result();
    assertAll(
        () -> assertEquals(Map.of("LINE_A", 75L), result.shippableByLine()),
        () -> assertEquals(30, result.heldCases()),
        () -> assertEquals(1, trackedOpener.closedCount()));
  }

  @Test
  void malformedLineIsSetAsideWithFileAndLineAndReadingContinues() throws IOException {
    Path log = SampleLogs.write(logDirectory, "LINE_B_shift07.log",
        "LINE_B,R1,STANDARD,10", "LINE_B,R2,STANDARD,1O7", "LINE_B,R3,STANDARD,5");

    reader(trackedOpener).readInto(log, tally);

    TallyResult result = tally.result();
    assertAll(
        () -> assertEquals(Map.of("LINE_B", 15L), result.shippableByLine()),
        () -> assertEquals(
            List.of(log + ":2: invalid record 'LINE_B,R2,STANDARD,1O7': For input string: \"1O7\""),
            result.reconciliation().rejectedRecords().stream().map(Object::toString).toList()),
        () -> assertTrue(result.reconciliation().reconciles()));
  }

  @Test
  void unknownRunTypeIsRejectedNotDropped() throws IOException {
    Path log = SampleLogs.write(logDirectory, "LINE_A_shift01.log", "LINE_A,R1,REWORK,90");

    reader(trackedOpener).readInto(log, tally);

    Reconciliation reconciliation = tally.result().reconciliation();
    assertAll(
        () -> assertEquals(1, reconciliation.recordsRead()),
        () -> assertEquals(1, reconciliation.rejectedCount()),
        () -> assertEquals(1, trackedOpener.closedCount()));
  }

  @Test
  void failureToOpenNamesTheLogAndKeepsTheCause() throws IOException {
    Path log = logDirectory.resolve("LINE_C_shift99.log");
    IOException diskError = new IOException("disk unavailable");
    when(failingOpener.open(log)).thenThrow(diskError);

    UncheckedIOException failure = assertThrows(
        UncheckedIOException.class, () -> reader(failingOpener).readInto(log, tally));

    assertAll(
        () -> assertEquals("Could not read shift log " + log, failure.getMessage()),
        () -> assertSame(diskError, failure.getCause()));
    verify(failingOpener).open(log);
  }

  private static ShiftLogReader reader(LogOpener opener) {
    return new ShiftLogReader(opener, new ShiftLogFormat());
  }
}
