package com.amalitech.cannery.domain;

/**
 * One production run read from a shift log.
 *
 * <p>Sealed so the compiler knows every kind of run. A {@code switch} over a {@code ProductionRun}
 * written without a {@code default} stops compiling the moment a new kind (such as rework runs) is
 * added to {@code permits}, so no place that counts runs can silently ignore the new kind.
 */
public sealed interface ProductionRun permits StandardRun, QualityHoldRun {

  String lineId();

  String runId();

  long cases();
}
