package com.amalitech.cannery.parsing;

import com.amalitech.cannery.domain.ProductionRun;
import com.amalitech.cannery.domain.QualityHoldRun;
import com.amalitech.cannery.domain.StandardRun;

/**
 * Turns one shift-log line ({@code LINE_A,LINE_A-S5-11,QUALITY_HOLD,101}) into a production run.
 *
 * <p>This is the only place that knows the text form of each run type. A type it does not know is
 * rejected, never skipped, so a new kind of run in the logs cannot vanish from the totals.
 */
public final class ShiftLogParser {

  private static final String FIELD_SEPARATOR = ",";
  private static final int FIELD_COUNT = 4;
  private static final int LINE_ID_FIELD = 0;
  private static final int RUN_ID_FIELD = 1;
  private static final int RUN_TYPE_FIELD = 2;
  private static final int CASES_FIELD = 3;
  private static final String STANDARD = "STANDARD";
  private static final String QUALITY_HOLD = "QUALITY_HOLD";

  public ProductionRun parse(String record) {
    String[] fields = record.split(FIELD_SEPARATOR, -1);
    if (fields.length != FIELD_COUNT) {
      throw new MalformedRecordException(
          "expected " + FIELD_COUNT + " fields but found " + fields.length + " in '" + record + "'");
    }
    try {
      return toRun(fields);
    } catch (IllegalArgumentException invalid) {
      throw new MalformedRecordException(
          "invalid record '" + record + "': " + invalid.getMessage(), invalid);
    }
  }

  private ProductionRun toRun(String[] fields) {
    String lineId = fields[LINE_ID_FIELD];
    String runId = fields[RUN_ID_FIELD];
    long cases = Long.parseLong(fields[CASES_FIELD]);
    return switch (fields[RUN_TYPE_FIELD]) {
      case STANDARD -> new StandardRun(lineId, runId, cases);
      case QUALITY_HOLD -> new QualityHoldRun(lineId, runId, cases);
      default -> throw new MalformedRecordException(
          "unknown run type '" + fields[RUN_TYPE_FIELD] + "' in run " + runId);
    };
  }
}
