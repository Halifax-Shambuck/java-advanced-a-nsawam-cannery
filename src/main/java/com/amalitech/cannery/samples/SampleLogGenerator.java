package com.amalitech.cannery.samples;

import com.amalitech.cannery.domain.ProductionRun;
import com.amalitech.cannery.domain.QualityHoldRun;
import com.amalitech.cannery.domain.StandardRun;
import com.amalitech.cannery.parsing.ShiftLogFormat;
import com.amalitech.cannery.stress.ExpectedTotals;
import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Writes a reproducible day of sample shift logs and the known correct answer for them. The fixed
 * seed makes every generation identical, so the stress harness always has the same answer key.
 */
public final class SampleLogGenerator {

  public static final int LOG_COUNT = 150;

  private static final int RUNS_PER_LOG = 60;
  private static final int PRODUCTION_LINES = 3;
  private static final long SEED = 42;
  private static final int MIN_CASES = 40;
  private static final int CASES_SPREAD = 121;
  private static final int HOLD_ODDS = 12;
  private static final String LOG_PATTERN = "*.log";

  private final Path directory;
  private final ShiftLogFormat format;

  public SampleLogGenerator(Path directory, ShiftLogFormat format) {
    this.directory = directory;
    this.format = format;
  }

  /** Replaces the sample logs and the answer key, and returns the answer. */
  public ExpectedTotals generate() throws IOException {
    deleteOldLogs();
    Random random = new Random(SEED);
    List<ProductionRun> allRuns = new ArrayList<>();
    for (int logIndex = 0; logIndex < LOG_COUNT; logIndex++) {
      allRuns.addAll(writeLog(ShiftSlot.forLog(logIndex), random));
    }
    ExpectedTotals expected = expectedTotals(allRuns);
    expected.write(directory.resolve(ExpectedTotals.FILE_NAME));
    return expected;
  }

  private void deleteOldLogs() throws IOException {
    Files.createDirectories(directory);
    try (DirectoryStream<Path> oldLogs = Files.newDirectoryStream(directory, LOG_PATTERN)) {
      for (Path oldLog : oldLogs) {
        Files.delete(oldLog);
      }
    }
  }

  // The order of the two random draws (cases, then hold) is what makes the data match the
  // original sample files byte for byte.
  private List<ProductionRun> writeLog(ShiftSlot slot, Random random) throws IOException {
    List<ProductionRun> runs = new ArrayList<>();
    StringBuilder text = new StringBuilder();
    for (int runNumber = 1; runNumber <= RUNS_PER_LOG; runNumber++) {
      String runId = slot.runId(runNumber);
      long cases = MIN_CASES + random.nextInt(CASES_SPREAD);
      ProductionRun run = random.nextInt(HOLD_ODDS) == 0
          ? new QualityHoldRun(slot.lineId(), runId, cases)
          : new StandardRun(slot.lineId(), runId, cases);
      runs.add(run);
      text.append(format.format(run)).append('\n');
    }
    Files.writeString(directory.resolve(slot.logFileName()), text.toString());
    return runs;
  }

  // Computed straight from the generated runs, not by the tally code, so the answer key stays
  // independent of the code it is used to check.
  private static ExpectedTotals expectedTotals(List<ProductionRun> runs) {
    long grandShippable = runs.stream()
        .filter(StandardRun.class::isInstance)
        .mapToLong(ProductionRun::cases)
        .sum();
    List<QualityHoldRun> heldRuns = runs.stream()
        .filter(QualityHoldRun.class::isInstance)
        .map(QualityHoldRun.class::cast)
        .toList();
    long heldCases = heldRuns.stream().mapToLong(QualityHoldRun::cases).sum();
    int distinctHoldNotes =
        (int) heldRuns.stream().map(QualityHoldRun::holdNote).distinct().count();
    return new ExpectedTotals(grandShippable, heldCases, distinctHoldNotes);
  }

  private record ShiftSlot(String lineId, int shift) {

    static ShiftSlot forLog(int logIndex) {
      String lineId = "LINE_" + (char) ('A' + logIndex % PRODUCTION_LINES);
      return new ShiftSlot(lineId, logIndex / PRODUCTION_LINES + 1);
    }

    String runId(int runNumber) {
      return lineId + "-S" + shift + "-" + runNumber;
    }

    String logFileName() {
      return String.format("%s_shift%02d.log", lineId, shift);
    }
  }
}
