package com.nsawam.cannery.cli;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.nsawam.cannery.stress.ExpectedTotals;
import com.nsawam.cannery.testsupport.SampleLogs;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class TallyCommandsTest {

  private static final int LOG_COUNT = 3;

  @TempDir Path dataDirectory;

  private final ByteArrayOutputStream printed = new ByteArrayOutputStream();
  private final PrintStream out = new PrintStream(printed, true, StandardCharsets.UTF_8);

  @Test
  void runOnACleanNightReportsEveryRecordAndExitsClean() throws Exception {
    SampleLogs.writeDay(dataDirectory, LOG_COUNT);

    int exitCode = execute("run");

    assertAll(
        () -> assertEquals(TallyCommands.EXIT_CLEAN, exitCode),
        () -> assertEquals("All records accounted for.", lastPrintedLine()));
  }

  @Test
  void noCommandMeansRun() throws Exception {
    SampleLogs.writeDay(dataDirectory, LOG_COUNT);

    execute();

    assertEquals("All records accounted for.", lastPrintedLine());
  }

  @Test
  void runWithAnExcludedRecordExitsWithItsOwnCode() throws Exception {
    SampleLogs.writeDay(dataDirectory, LOG_COUNT);
    SampleLogs.write(dataDirectory, "LINE_A_shift99.log", "LINE_A,R1,REWORK,90");

    int exitCode = execute("run");

    assertAll(
        () -> assertEquals(TallyCommands.EXIT_RECORDS_EXCLUDED, exitCode),
        () -> assertTrue(printedLines().get(0).startsWith("RECONCILIATION FAILED: 1 records")));
  }

  @Test
  void stressRunsTheGivenRunsAndThreadsAgainstTheAnswerKey() throws Exception {
    writeDayWithAnswerKey();

    int exitCode = execute("stress", "3", "2");

    assertAll(
        () -> assertEquals(TallyCommands.EXIT_CLEAN, exitCode),
        () -> assertEquals(
            "--- 3 runs on 2 threads: 0 wrong, 0 with a crashed worker, 3 correct",
            printedLines().get(0)));
  }

  @Test
  void stressWithoutCountsUsesTheDefaults() throws Exception {
    writeDayWithAnswerKey();

    execute("stress");

    assertTrue(printedLines().get(0).startsWith("--- 200 runs on 16 threads: 0 wrong"));
  }

  @Test
  void stressWithOnlyRunsUsesTheDefaultThreads() throws Exception {
    writeDayWithAnswerKey();

    execute("stress", "2");

    assertTrue(printedLines().get(0).startsWith("--- 2 runs on 16 threads: 0 wrong"));
  }

  @Test
  void generateWritesTheSampleDayAndPrintsItsAnswer() throws Exception {
    int exitCode = execute("generate");

    assertAll(
        () -> assertEquals(TallyCommands.EXIT_CLEAN, exitCode),
        () -> assertEquals(
            "Generated 150 files. Expected: grand total 822257, held cases 73815, "
                + "740 held-run notes.",
            lastPrintedLine()));
  }

  private void writeDayWithAnswerKey() throws IOException {
    ExpectedTotals expected = SampleLogs.writeDay(dataDirectory, LOG_COUNT);
    expected.write(dataDirectory.resolve(ExpectedTotals.FILE_NAME));
  }

  private int execute(String... args) throws IOException, InterruptedException {
    return new TallyCommands(dataDirectory, out).execute(args);
  }

  private List<String> printedLines() {
    return printed.toString(StandardCharsets.UTF_8).lines().toList();
  }

  private String lastPrintedLine() {
    List<String> lines = printedLines();
    return lines.get(lines.size() - 1);
  }
}
