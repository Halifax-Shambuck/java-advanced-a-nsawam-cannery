package com.amalitech.cannery.report;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.amalitech.cannery.tally.TallyResult;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class TallyReportTest {

  @Test
  void printsTheOriginalReportFormatWithLinesInOrder() {
    ByteArrayOutputStream printed = new ByteArrayOutputStream();
    TallyResult result = new TallyResult(
        Map.of("LINE_C", 30L, "LINE_A", 10L, "LINE_B", 20L), 7, Set.of("note 1", "note 2"));

    new TallyReport(new PrintStream(printed, true, StandardCharsets.UTF_8)).print(result);

    assertEquals(
        List.of(
            "Shippable cases per line:",
            "  LINE_A: 10",
            "  LINE_B: 20",
            "  LINE_C: 30",
            "Held cases: 7 (2 held runs)",
            "Grand shippable total: 60"),
        printed.toString(StandardCharsets.UTF_8).lines().toList());
  }
}
