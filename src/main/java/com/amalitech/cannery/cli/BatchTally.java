package com.amalitech.cannery.cli;

import com.amalitech.cannery.io.ShiftLogDirectory;
import com.amalitech.cannery.io.TrackedLogOpener;
import com.amalitech.cannery.parsing.ShiftLogFormat;
import com.amalitech.cannery.report.StressReport;
import com.amalitech.cannery.report.TallyReport;
import com.amalitech.cannery.samples.SampleLogGenerator;
import com.amalitech.cannery.stress.ExpectedTotals;
import com.amalitech.cannery.stress.StressHarness;
import com.amalitech.cannery.stress.StressSettings;
import com.amalitech.cannery.tally.ShiftLogReader;
import com.amalitech.cannery.tally.TallyJob;
import com.amalitech.cannery.tally.TallyResult;
import java.io.IOException;
import java.nio.file.Path;

/**
 * Nsawam Cannery nightly production tally: reads the day's shift logs and reports the shippable
 * cases per production line, with quality-hold cases counted apart.
 *
 * <p>Commands: {@code run} (default), {@code stress [runs] [threads]}, {@code generate}. This class
 * only wires the parts together; it is the one place that creates them.
 */
public final class BatchTally {

  private static final Path DATA_DIRECTORY = Path.of("data");
  private static final int RUN_THREADS = 8;
  private static final int DEFAULT_STRESS_RUNS = 200;
  private static final int DEFAULT_STRESS_THREADS = 16;
  private static final int COMMAND_ARGUMENT = 0;
  private static final int RUNS_ARGUMENT = 1;
  private static final int THREADS_ARGUMENT = 2;
  private static final int EXIT_RECORDS_EXCLUDED = 2;

  private BatchTally() {}

  public static void main(String[] args) throws IOException, InterruptedException {
    String command = args.length > COMMAND_ARGUMENT ? args[COMMAND_ARGUMENT] : "run";
    switch (command) {
      case "generate" -> generate();
      case "stress" -> stress(stressSettings(args));
      default -> run();
    }
  }

  // A non-zero exit lets the scheduler that runs the night job flag the morning that the totals
  // are incomplete, even if nobody reads the banner.
  private static void run() throws IOException, InterruptedException {
    TallyResult result = newTallyJob(new TrackedLogOpener()).tally(RUN_THREADS);
    new TallyReport(System.out).print(result);
    if (!result.reconciliation().isClean()) {
      System.exit(EXIT_RECORDS_EXCLUDED);
    }
  }

  private static void stress(StressSettings settings) throws IOException, InterruptedException {
    TrackedLogOpener logOpener = new TrackedLogOpener();
    ExpectedTotals expected = ExpectedTotals.read(DATA_DIRECTORY.resolve(ExpectedTotals.FILE_NAME));
    StressHarness harness = new StressHarness(newTallyJob(logOpener), logOpener, expected);
    new StressReport(System.out).print(harness.run(settings));
  }

  private static void generate() throws IOException {
    SampleLogGenerator generator = new SampleLogGenerator(DATA_DIRECTORY, new ShiftLogFormat());
    ExpectedTotals expected = generator.generate();
    System.out.println("Generated " + SampleLogGenerator.LOG_COUNT + " files. Expected: "
        + "grand total " + expected.grandShippable() + ", held cases " + expected.heldCases() + ", "
        + expected.heldRuns() + " held-run notes.");
  }

  private static TallyJob newTallyJob(TrackedLogOpener logOpener) {
    ShiftLogReader logReader = new ShiftLogReader(logOpener, new ShiftLogFormat());
    return new TallyJob(new ShiftLogDirectory(DATA_DIRECTORY), logReader);
  }

  private static StressSettings stressSettings(String[] args) {
    return new StressSettings(
        intArgument(args, RUNS_ARGUMENT, DEFAULT_STRESS_RUNS),
        intArgument(args, THREADS_ARGUMENT, DEFAULT_STRESS_THREADS));
  }

  private static int intArgument(String[] args, int position, int fallback) {
    return args.length > position ? Integer.parseInt(args[position]) : fallback;
  }
}
