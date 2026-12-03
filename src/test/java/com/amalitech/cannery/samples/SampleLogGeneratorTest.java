package com.amalitech.cannery.samples;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.amalitech.cannery.io.ShiftLogDirectory;
import com.amalitech.cannery.io.TrackedLogOpener;
import com.amalitech.cannery.parsing.ShiftLogFormat;
import com.amalitech.cannery.stress.ExpectedTotals;
import com.amalitech.cannery.tally.ShiftLogReader;
import com.amalitech.cannery.tally.TallyJob;
import com.amalitech.cannery.tally.TallyResult;
import java.io.IOException;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SampleLogGeneratorTest {

  @TempDir Path dataDirectory;

  @Test
  void generatesTheSampleDayWithTheKnownAnswer() throws Exception {
    ExpectedTotals expected = generateSampleDay();

    assertAll(
        () -> assertEquals(new ExpectedTotals(822_257, 73_815, 740), expected),
        () -> assertEquals(expected, ExpectedTotals.read(dataDirectory.resolve("EXPECTED.txt"))),
        () -> assertEquals(
            SampleLogGenerator.LOG_COUNT, new ShiftLogDirectory(dataDirectory).listLogs().size()));
  }

  @Test
  void generatedLogsTallyToTheGeneratedAnswer() throws Exception {
    ExpectedTotals expected = generateSampleDay();
    ShiftLogReader logReader = new ShiftLogReader(new TrackedLogOpener(), new ShiftLogFormat());

    TallyResult result = new TallyJob(new ShiftLogDirectory(dataDirectory), logReader).tally(8);

    assertTrue(expected.matches(result));
  }

  private ExpectedTotals generateSampleDay() throws IOException {
    return new SampleLogGenerator(dataDirectory, new ShiftLogFormat()).generate();
  }
}
