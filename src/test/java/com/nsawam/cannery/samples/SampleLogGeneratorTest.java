package com.nsawam.cannery.samples;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.nsawam.cannery.io.ShiftLogDirectory;
import com.nsawam.cannery.io.TrackedLogOpener;
import com.nsawam.cannery.parsing.ShiftLogFormat;
import com.nsawam.cannery.stress.ExpectedTotals;
import com.nsawam.cannery.tally.ShiftLogReader;
import com.nsawam.cannery.tally.TallyJob;
import com.nsawam.cannery.tally.TallyResult;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SampleLogGeneratorTest {

  // The answer the original sample data was shipped with, so the generator must reproduce it.
  private static final ExpectedTotals SAMPLE_DAY_ANSWER =
      new ExpectedTotals(822_257, 73_815, 740);
  private static final int THREADS = 8;

  @TempDir Path dataDirectory;

  @Test
  void returnsTheAnswerTheOriginalSampleDataHad() throws IOException {
    assertEquals(SAMPLE_DAY_ANSWER, generateSampleDay());
  }

  @Test
  void writesTheAnswerKeyItReturns() throws IOException {
    ExpectedTotals expected = generateSampleDay();

    assertEquals(expected, ExpectedTotals.read(dataDirectory.resolve(ExpectedTotals.FILE_NAME)));
  }

  @Test
  void writesOneLogPerShiftOfEachLine() throws IOException {
    generateSampleDay();

    assertEquals(
        SampleLogGenerator.LOG_COUNT, new ShiftLogDirectory(dataDirectory).listLogs().size());
  }

  @Test
  void replacesLogsLeftFromAnEarlierRun() throws IOException {
    Path staleLog = dataDirectory.resolve("LINE_Z_shift99.log");
    Files.writeString(staleLog, "LINE_Z,R1,STANDARD,1\n");

    generateSampleDay();

    assertEquals(
        SampleLogGenerator.LOG_COUNT, new ShiftLogDirectory(dataDirectory).listLogs().size());
  }

  @Test
  void generatedLogsTallyToTheGeneratedAnswer() throws Exception {
    ExpectedTotals expected = generateSampleDay();
    ShiftLogReader logReader = new ShiftLogReader(new TrackedLogOpener(), new ShiftLogFormat());

    TallyResult result =
        new TallyJob(new ShiftLogDirectory(dataDirectory), logReader).tally(THREADS);

    assertTrue(expected.matches(result));
  }

  private ExpectedTotals generateSampleDay() throws IOException {
    return new SampleLogGenerator(dataDirectory, new ShiftLogFormat()).generate();
  }
}
