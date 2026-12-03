package com.amalitech.cannery.parsing;

import com.amalitech.cannery.domain.ProductionRun;
import com.amalitech.cannery.domain.QualityHoldRun;
import com.amalitech.cannery.domain.StandardRun;

/**
 * The text form of a shift-log line, {@code LINE_A,LINE_A-S5-11,QUALITY_HOLD,101}, in both
 * directions.
 *
 * <p>This is the only place that knows the text name of each run type. Parsing rejects a type it
 * does not know instead of skipping it, so a new kind of run in the logs cannot vanish from the
 * totals; formatting switches over the sealed type, so it stops compiling until a new kind has a
 * text name.
 */
public final class ShiftLogFormat {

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
          "expected " + FIELD_COUNT + " fields but found " + fields.length
              + " in '" + record + "'");
    }
    try {
      return toRun(fields);
    } catch (IllegalArgumentException invalid) {
      throw new MalformedRecordException(
          "invalid record '" + record + "': " + invalid.getMessage(), invalid);
    }
  }

  public String format(ProductionRun run) {
    String runType = switch (run) {
      case StandardRun standard -> STANDARD;
      case QualityHoldRun held -> QUALITY_HOLD;
    };
    return String.join(
        FIELD_SEPARATOR, run.lineId(), run.runId(), runType, Long.toString(run.cases()));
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
