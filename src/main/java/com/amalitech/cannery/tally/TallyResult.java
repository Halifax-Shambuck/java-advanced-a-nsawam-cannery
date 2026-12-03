package com.amalitech.cannery.tally;

import java.util.Map;
import java.util.Set;

/**
 * The finished totals of one night's job.
 *
 * @param shippableByLine shippable cases per production line
 * @param heldCases quality-hold cases, counted apart because held stock cannot ship yet
 * @param holdNotes one note per held run, for the morning shift
 * @param reconciliation proof that every record read was counted or listed as rejected
 */
public record TallyResult(
    Map<String, Long> shippableByLine,
    long heldCases,
    Set<String> holdNotes,
    Reconciliation reconciliation) {

  // Records are only shallowly immutable: copy the collections so nobody can change a result
  // after it is made, including the live concurrent maps it was built from.
  public TallyResult {
    shippableByLine = Map.copyOf(shippableByLine);
    holdNotes = Set.copyOf(holdNotes);
  }

  public long grandShippableTotal() {
    return shippableByLine.values().stream().mapToLong(Long::longValue).sum();
  }

  public int heldRunCount() {
    return holdNotes.size();
  }
}
