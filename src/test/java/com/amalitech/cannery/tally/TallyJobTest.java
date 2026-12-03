package com.amalitech.cannery.tally;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.amalitech.cannery.io.ShiftLogDirectory;
import com.amalitech.cannery.io.TrackedLogOpener;
import com.amalitech.cannery.parsing.MalformedRecordException;
import com.amalitech.cannery.parsing.ShiftLogFormat;
import com.amalitech.cannery.stress.ExpectedTotals;
import com.amalitech.cannery.testsupport.SampleLogs;
import java.io.IOException;
import java.nio.file.Path;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class TallyJobTest {

  private static final int LOG_COUNT = 60;
  private static final int THREADS = 16;

  @TempDir Path logDirectory;

  private final TrackedLogOpener logOpener = new TrackedLogOpener();

  @RepeatedTest(20)
  void parallelTallyIsExactAndClosesEveryLog() throws Exception {
    ExpectedTotals expected = SampleLogs.writeDay(logDirectory, LOG_COUNT);

    TallyResult result = newJob().tally(THREADS);

    assertAll(
        () -> assertTrue(expected.matches(result)),
        () -> assertEquals(LOG_COUNT, logOpener.openedCount()),
        () -> assertEquals(LOG_COUNT, logOpener.closedCount()));
  }

  @Test
  void aFailedLogStopsTheTallyAndIsNamed() throws IOException {
    SampleLogs.writeDay(logDirectory, LOG_COUNT);
    Path brokenLog =
        SampleLogs.write(logDirectory, "LINE_B_shift99.log", "LINE_B,R1,STANDARD,1O7");

    TallyFailedException failure =
        assertThrows(TallyFailedException.class, () -> newJob().tally(THREADS));

    assertAll(
        () -> assertEquals("Failed to tally shift log " + brokenLog, failure.getMessage()),
        () -> assertInstanceOf(MalformedRecordException.class, failure.getCause()),
        () -> assertEquals(logOpener.openedCount(), logOpener.closedCount()));
  }

  private TallyJob newJob() {
    ShiftLogReader logReader = new ShiftLogReader(logOpener, new ShiftLogFormat());
    return new TallyJob(new ShiftLogDirectory(logDirectory), logReader);
  }
}
