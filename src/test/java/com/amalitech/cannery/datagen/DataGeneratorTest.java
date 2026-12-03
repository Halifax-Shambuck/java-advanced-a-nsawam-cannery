package com.amalitech.cannery.datagen;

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
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DataGeneratorTest {

  @TempDir Path dataDirectory;

  @Test
  void generatesTheSampleDayWithTheKnownAnswer() throws Exception {
    ExpectedTotals expected = new DataGenerator(dataDirectory, new ShiftLogFormat()).generate();

    assertAll(
        () -> assertEquals(new ExpectedTotals(822_257, 73_815, 740), expected),
        () -> assertEquals(expected, ExpectedTotals.read(dataDirectory.resolve("EXPECTED.txt"))),
        () -> assertEquals(
            DataGenerator.LOG_COUNT, new ShiftLogDirectory(dataDirectory).listLogs().size()));
  }

  @Test
  void generatedLogsTallyToTheGeneratedAnswer() throws Exception {
    ExpectedTotals expected = new DataGenerator(dataDirectory, new ShiftLogFormat()).generate();
    ShiftLogReader logReader = new ShiftLogReader(new TrackedLogOpener(), new ShiftLogFormat());

    TallyResult result = new TallyJob(new ShiftLogDirectory(dataDirectory), logReader).tally(8);

    assertTrue(expected.matches(result));
  }
}
