package com.amalitech.cannery.report;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.amalitech.cannery.stress.StressOutcome;
import com.amalitech.cannery.stress.StressSettings;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;

class StressReportTest {

  @Test
  void printsSampleFailuresThenTheOriginalSummaryLines() {
    ByteArrayOutputStream printed = new ByteArrayOutputStream();
    StressOutcome outcome =
        new StressOutcome(
            new StressSettings(200, 16), 2, 1, List.of("run 3: x", "run 9: y"), 30, 30);

    new StressReport(new PrintStream(printed, true, StandardCharsets.UTF_8)).print(outcome);

    assertEquals(
        List.of(
            "run 3: x",
            "run 9: y",
            "--- 200 runs on 16 threads: 2 wrong, 1 with a crashed worker, 198 correct",
            "--- log readers opened: 30, closed: 30"),
        printed.toString(StandardCharsets.UTF_8).lines().toList());
  }
}
