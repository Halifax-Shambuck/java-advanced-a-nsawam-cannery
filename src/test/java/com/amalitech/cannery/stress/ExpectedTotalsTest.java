package com.amalitech.cannery.stress;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.amalitech.cannery.tally.Reconciliation;
import com.amalitech.cannery.tally.TallyResult;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ExpectedTotalsTest {

  private static final ExpectedTotals EXPECTED = new ExpectedTotals(100, 7, 1);
  private static final Reconciliation CLEAN = new Reconciliation(0, 0, 0, List.of());

  @TempDir Path directory;

  @Test
  void writesAndReadsTheAnswerKeyFormat() throws IOException {
    Path file = directory.resolve(ExpectedTotals.FILE_NAME);

    EXPECTED.write(file);

    assertEquals("100,7,1\n", Files.readString(file));
    assertEquals(EXPECTED, ExpectedTotals.read(file));
  }

  @Test
  void matchesOnlyWhenEveryFigureAgrees() {
    TallyResult correct = new TallyResult(Map.of("LINE_A", 100L), 7, Set.of("note"), CLEAN);
    TallyResult heldShort = new TallyResult(Map.of("LINE_A", 100L), 6, Set.of("note"), CLEAN);
    TallyResult noteMissing = new TallyResult(Map.of("LINE_A", 100L), 7, Set.of(), CLEAN);

    assertTrue(EXPECTED.matches(correct));
    assertFalse(EXPECTED.matches(heldShort));
    assertFalse(EXPECTED.matches(noteMissing));
  }
}
