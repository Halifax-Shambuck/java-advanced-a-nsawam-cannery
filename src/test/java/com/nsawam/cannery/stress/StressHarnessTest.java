package com.nsawam.cannery.stress;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.nsawam.cannery.io.ShiftLogDirectory;
import com.nsawam.cannery.io.TrackedLogOpener;
import com.nsawam.cannery.parsing.ShiftLogFormat;
import com.nsawam.cannery.tally.ShiftLogReader;
import com.nsawam.cannery.tally.TallyJob;
import com.nsawam.cannery.testsupport.SampleLogs;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class StressHarnessTest {

  private static final int LOG_COUNT = 12;
  private static final StressSettings SETTINGS = new StressSettings(25, 8);
  private static final StressSettings SHORT_SETTINGS = new StressSettings(3, 4);
  private static final int DESCRIBED_FAILURES = 10;

  @TempDir Path logDirectory;

  private final TrackedLogOpener logOpener = new TrackedLogOpener();

  @Test
  void everyRunMatchesTheCorrectAnswer() throws Exception {
    ExpectedTotals expected = SampleLogs.writeDay(logDirectory, LOG_COUNT);

    StressOutcome outcome = harness(expected).run(SETTINGS);

    assertAll(
        () -> assertEquals(0, outcome.wrongRuns()),
        () -> assertEquals(0, outcome.crashedRuns()),
        () -> assertEquals(SETTINGS.runs(), outcome.correctRuns()),
        () -> assertEquals(SETTINGS.runs() * LOG_COUNT, outcome.readersOpened()),
        () -> assertEquals(outcome.readersOpened(), outcome.readersClosed()));
  }

  @Test
  void wrongAnswersAreCountedAndOnlyTheFirstTenDescribed() throws Exception {
    ExpectedTotals actual = SampleLogs.writeDay(logDirectory, LOG_COUNT);
    ExpectedTotals offByOne =
        new ExpectedTotals(actual.grandShippable() + 1, actual.heldCases(), actual.heldRuns());

    StressOutcome outcome = harness(offByOne).run(SETTINGS);

    assertAll(
        () -> assertEquals(SETTINGS.runs(), outcome.wrongRuns()),
        () -> assertEquals(DESCRIBED_FAILURES, outcome.sampleFailures().size()),
        () -> assertTrue(outcome.sampleFailures().get(0).startsWith("run 0: grand ")));
  }

  @Test
  void aFailingRunIsCountedAsCrashedNotHidden() throws Exception {
    ExpectedTotals expected = SampleLogs.writeDay(logDirectory, LOG_COUNT);
    Files.createDirectory(logDirectory.resolve("LINE_A_shift99.log"));

    StressOutcome outcome = harness(expected).run(SHORT_SETTINGS);

    assertAll(
        () -> assertEquals(SHORT_SETTINGS.runs(), outcome.crashedRuns()),
        () -> assertEquals(SHORT_SETTINGS.runs(), outcome.wrongRuns()),
        () -> assertTrue(outcome.sampleFailures().get(0).contains("LINE_A_shift99.log")));
  }

  @Test
  void aRunWithRejectedRecordsIsWrongEvenIfTotalsMatch() throws Exception {
    ExpectedTotals expected = SampleLogs.writeDay(logDirectory, LOG_COUNT);
    SampleLogs.write(logDirectory, "LINE_A_shift99.log", "LINE_A,R1,STANDARD,1O7");

    StressOutcome outcome = harness(expected).run(SHORT_SETTINGS);

    assertAll(
        () -> assertEquals(SHORT_SETTINGS.runs(), outcome.wrongRuns()),
        () -> assertEquals(0, outcome.crashedRuns()),
        () -> assertTrue(outcome.sampleFailures().get(0).endsWith("rejected records 1")));
  }

  private StressHarness harness(ExpectedTotals expected) {
    ShiftLogReader logReader = new ShiftLogReader(logOpener, new ShiftLogFormat());
    TallyJob job = new TallyJob(new ShiftLogDirectory(logDirectory), logReader);
    return new StressHarness(job, logOpener, expected);
  }
}
