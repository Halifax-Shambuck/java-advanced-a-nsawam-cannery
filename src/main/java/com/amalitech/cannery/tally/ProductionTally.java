package com.amalitech.cannery.tally;

import com.amalitech.cannery.domain.ProductionRun;
import com.amalitech.cannery.domain.QualityHoldRun;
import com.amalitech.cannery.domain.StandardRun;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.LongAdder;

/**
 * The running totals for one night's job. Many worker threads record runs into the same tally at
 * once, so every field is a concurrent structure whose update is a single atomic step; no lock is
 * shared across the whole tally, so the workers do not take turns.
 */
public final class ProductionTally {

  // merge() adds to a line's total as one atomic step per key: two threads adding to the same
  // line can no longer overwrite each other (the original lost update).
  private final Map<String, Long> shippableByLine = new ConcurrentHashMap<>();
  // LongAdder because many threads add and the total is read once, after every task has finished.
  private final LongAdder heldCases = new LongAdder();
  // A set's add() is an atomic "insert if absent": no duplicate notes, no lost notes, and no
  // ConcurrentModificationException while other threads add.
  private final Set<String> holdNotes = ConcurrentHashMap.newKeySet();
  private final LongAdder recordsRead = new LongAdder();
  private final LongAdder standardRecords = new LongAdder();
  private final LongAdder heldRecords = new LongAdder();
  private final Queue<RejectedRecord> rejectedRecords = new ConcurrentLinkedQueue<>();

  public void countRecordRead() {
    recordsRead.increment();
  }

  // No default branch on purpose: adding a new kind of ProductionRun makes this switch fail to
  // compile until the new kind is counted, instead of silently dropping it.
  public void record(ProductionRun run) {
    switch (run) {
      case StandardRun standard -> {
        shippableByLine.merge(standard.lineId(), standard.cases(), Long::sum);
        standardRecords.increment();
      }
      case QualityHoldRun held -> {
        heldCases.add(held.cases());
        holdNotes.add(held.holdNote());
        heldRecords.increment();
      }
    }
  }

  public void reject(RejectedRecord rejected) {
    rejectedRecords.add(rejected);
  }

  /** An immutable copy of the totals; call it only after every worker has finished. */
  public TallyResult result() {
    Reconciliation reconciliation = new Reconciliation(
        recordsRead.sum(), standardRecords.sum(), heldRecords.sum(), List.copyOf(rejectedRecords));
    return new TallyResult(shippableByLine, heldCases.sum(), holdNotes, reconciliation);
  }
}
