package com.amalitech.cannery.tally;

import com.amalitech.cannery.io.LogLine;
import com.amalitech.cannery.io.LogLocation;
import com.amalitech.cannery.io.LogOpener;
import com.amalitech.cannery.parsing.MalformedRecordException;
import com.amalitech.cannery.parsing.ShiftLogFormat;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;

/** Reads one shift log, line by line, into a tally. */
public final class ShiftLogReader {

  private final LogOpener logOpener;
  private final ShiftLogFormat format;

  public ShiftLogReader(LogOpener logOpener, ShiftLogFormat format) {
    this.logOpener = logOpener;
    this.format = format;
  }

  /**
   * Counts every line of the log into the tally; a line that cannot be parsed is set aside as a
   * rejected record.
   *
   * @throws UncheckedIOException if the log cannot be read, since then nobody knows what it held
   */
  public void readInto(Path log, ProductionTally tally) {
    // Must close on every exit, a failed read included: an unclosed reader keeps its file handle
    // until garbage collection, and one night opens thousands of logs.
    try (BufferedReader reader = logOpener.open(log)) {
      int lineNumber = 0;
      String text;
      while ((text = reader.readLine()) != null) {
        lineNumber++;
        recordOrReject(new LogLine(new LogLocation(log, lineNumber), text), tally);
      }
    } catch (IOException e) {
      throw new UncheckedIOException("Could not read shift log " + log, e);
    }
  }

  // One bad line must not stop the whole night's report, nor vanish: it is kept with its file and
  // line number, and the report flags the night as not reconciled.
  private void recordOrReject(LogLine line, ProductionTally tally) {
    tally.countRecordRead();
    try {
      tally.record(format.parse(line.text()));
    } catch (MalformedRecordException malformed) {
      tally.reject(new RejectedRecord(line.location(), malformed.getMessage()));
    }
  }
}
