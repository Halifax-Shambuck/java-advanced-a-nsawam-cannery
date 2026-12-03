package com.amalitech.cannery.tally;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class TallyResultTest {

  private static final Reconciliation CLEAN = new Reconciliation(0, 0, 0, List.of());

  @Test
  void grandTotalSumsEveryLineAndHeldRunsCountNotes() {
    TallyResult result = new TallyResult(
        Map.of("LINE_A", 100L, "LINE_B", 23L), 7, Set.of("note 1", "note 2"), CLEAN);

    assertAll(
        () -> assertEquals(123, result.grandShippableTotal()),
        () -> assertEquals(2, result.heldRunCount()));
  }

  @Test
  void laterChangesToTheSourceDoNotChangeTheResult() {
    Map<String, Long> shippable = new HashMap<>(Map.of("LINE_A", 100L));
    Set<String> notes = new HashSet<>(Set.of("note 1"));
    TallyResult result = new TallyResult(shippable, 0, notes, CLEAN);

    shippable.put("LINE_A", 999L);
    notes.add("note 2");

    assertAll(
        () -> assertEquals(100, result.grandShippableTotal()),
        () -> assertEquals(1, result.heldRunCount()));
  }

  @Test
  void resultCannotBeChangedThroughItsAccessors() {
    TallyResult result = new TallyResult(Map.of("LINE_A", 1L), 0, Set.of(), CLEAN);

    assertThrows(
        UnsupportedOperationException.class, () -> result.shippableByLine().put("LINE_B", 2L));
  }
}
