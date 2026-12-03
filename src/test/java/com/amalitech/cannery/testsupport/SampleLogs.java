package com.amalitech.cannery.testsupport;

import com.amalitech.cannery.stress.ExpectedTotals;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Writes small shift-log folders whose correct totals are known by construction. */
public final class SampleLogs {

  public static final int STANDARD_RUNS_PER_LOG = 9;
  public static final long STANDARD_CASES = 10;
  public static final long HELD_CASES = 5;

  private static final String[] LINE_IDS = {"LINE_A", "LINE_B", "LINE_C"};

  private SampleLogs() {}

  public static Path write(Path directory, String fileName, String... lines) throws IOException {
    return Files.writeString(directory.resolve(fileName), String.join("\n", lines) + "\n");
  }

  /**
   * Writes {@code logCount} logs, each with nine standard runs of 10 cases and one held run of 5
   * cases, and returns the correct answer for them.
   */
  public static ExpectedTotals writeDay(Path directory, int logCount) throws IOException {
    for (int logIndex = 0; logIndex < logCount; logIndex++) {
      String lineId = LINE_IDS[logIndex % LINE_IDS.length];
      String fileName = String.format("%s_shift%02d.log", lineId, logIndex);
      write(directory, fileName, logLines(lineId, logIndex));
    }
    long grandShippable = logCount * STANDARD_RUNS_PER_LOG * STANDARD_CASES;
    return new ExpectedTotals(grandShippable, logCount * HELD_CASES, logCount);
  }

  private static String[] logLines(String lineId, int logIndex) {
    List<String> lines = new ArrayList<>();
    for (int run = 1; run <= STANDARD_RUNS_PER_LOG; run++) {
      String runId = lineId + "-L" + logIndex + "-" + run;
      lines.add(lineId + "," + runId + ",STANDARD," + STANDARD_CASES);
    }
    lines.add(lineId + "," + lineId + "-L" + logIndex + "-held,QUALITY_HOLD," + HELD_CASES);
    return lines.toArray(String[]::new);
  }
}
