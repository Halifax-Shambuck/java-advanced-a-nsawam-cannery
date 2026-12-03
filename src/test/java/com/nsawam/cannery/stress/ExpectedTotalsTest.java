package com.nsawam.cannery.stress;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.nsawam.cannery.tally.Reconciliation;
import com.nsawam.cannery.tally.TallyResult;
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
  private static final Map<String, Long> CORRECT_SHIPPABLE = Map.of("LINE_A", 100L);
  private static final Set<String> CORRECT_NOTES = Set.of("note");

  @TempDir Path directory;

  @Test
  void writesGrandHeldAndHeldRunsOnOneLine() throws IOException {
    Path file = directory.resolve(ExpectedTotals.FILE_NAME);

    EXPECTED.write(file);

    assertEquals("100,7,1\n", Files.readString(file));
  }

  @Test
  void readsBackWhatItWrote() throws IOException {
    Path file = directory.resolve(ExpectedTotals.FILE_NAME);
    EXPECTED.write(file);

    assertEquals(EXPECTED, ExpectedTotals.read(file));
  }

  @Test
  void matchesWhenEveryFigureAgrees() {
    assertTrue(EXPECTED.matches(new TallyResult(CORRECT_SHIPPABLE, 7, CORRECT_NOTES, CLEAN)));
  }

  @Test
  void doesNotMatchWhenTheGrandTotalDiffers() {
    TallyResult grandShort = new TallyResult(Map.of("LINE_A", 99L), 7, CORRECT_NOTES, CLEAN);

    assertFalse(EXPECTED.matches(grandShort));
  }

  @Test
  void doesNotMatchWhenHeldCasesDiffer() {
    TallyResult heldShort = new TallyResult(CORRECT_SHIPPABLE, 6, CORRECT_NOTES, CLEAN);

    assertFalse(EXPECTED.matches(heldShort));
  }

  @Test
  void doesNotMatchWhenAHoldNoteIsMissing() {
    TallyResult noteMissing = new TallyResult(CORRECT_SHIPPABLE, 7, Set.of(), CLEAN);

    assertFalse(EXPECTED.matches(noteMissing));
  }
}
