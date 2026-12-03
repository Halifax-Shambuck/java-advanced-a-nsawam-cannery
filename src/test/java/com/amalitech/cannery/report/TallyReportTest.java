package com.amalitech.cannery.report;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.amalitech.cannery.io.LogLocation;
import com.amalitech.cannery.tally.Reconciliation;
import com.amalitech.cannery.tally.RejectedRecord;
import com.amalitech.cannery.tally.TallyResult;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class TallyReportTest {

  private static final Map<String, Long> SHIPPABLE =
      Map.of("LINE_C", 30L, "LINE_A", 10L, "LINE_B", 20L);
  private static final Set<String> NOTES = Set.of("note 1", "note 2");
  private static final List<String> ORIGINAL_REPORT_LINES = List.of(
      "Shippable cases per line:",
      "  LINE_A: 10",
      "  LINE_B: 20",
      "  LINE_C: 30",
      "Held cases: 7 (2 held runs)",
      "Grand shippable total: 60");

  private final ByteArrayOutputStream printed = new ByteArrayOutputStream();
  private final TallyReport report =
      new TallyReport(new PrintStream(printed, true, StandardCharsets.UTF_8));

  @Test
  void cleanNightPrintsTheOriginalReportThenReconciliation() {
    report.print(new TallyResult(SHIPPABLE, 7, NOTES, new Reconciliation(8, 6, 2, List.of())));

    List<String> expected = new ArrayList<>(ORIGINAL_REPORT_LINES);
    expected.add("Reconciliation: 8 records read = 6 standard + 2 quality-hold + 0 rejected");
    expected.add("All records accounted for.");
    assertEquals(expected, printedLines());
  }

  @Test
  void excludedRecordsPutABannerAboveTheTotalsAndAreListed() {
    RejectedRecord rejected = new RejectedRecord(
        new LogLocation(Path.of("data", "LINE_B_shift07.log"), 30), "invalid record");

    report.print(
        new TallyResult(SHIPPABLE, 7, NOTES, new Reconciliation(9, 6, 2, List.of(rejected))));

    List<String> expected = new ArrayList<>();
    expected.add("RECONCILIATION FAILED: 1 records excluded from the totals below");
    expected.addAll(ORIGINAL_REPORT_LINES);
    expected.add("Reconciliation: 9 records read = 6 standard + 2 quality-hold + 1 rejected");
    expected.add("  excluded " + rejected);
    assertEquals(expected, printedLines());
  }

  @Test
  void countsThatDoNotAddUpAreFlagged() {
    report.print(new TallyResult(SHIPPABLE, 7, NOTES, new Reconciliation(9, 6, 2, List.of())));

    assertEquals(
        "RECONCILIATION FAILED: 9 records read but 8 accounted for", printedLines().get(0));
  }

  @Test
  void onlyTheFirstTwentyRejectionsAreListed() {
    List<RejectedRecord> rejections = IntStream.rangeClosed(1, 25)
        .mapToObj(line -> new RejectedRecord(new LogLocation(Path.of("x.log"), line), "bad"))
        .toList();

    report.print(new TallyResult(Map.of(), 0, Set.of(), new Reconciliation(25, 0, 0, rejections)));

    List<String> lines = printedLines();
    assertEquals("  ... and 5 more excluded records", lines.get(lines.size() - 1));
  }

  private List<String> printedLines() {
    return printed.toString(StandardCharsets.UTF_8).lines().toList();
  }
}
