package com.nsawam.cannery.stress;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class StressSettingsTest {

  @ParameterizedTest
  @CsvSource({"0, 8", "10, 0"})
  void rejectsFewerThanOneRunOrThread(int runs, int threads) {
    IllegalArgumentException invalid =
        assertThrows(IllegalArgumentException.class, () -> new StressSettings(runs, threads));

    assertEquals(
        "runs and threads must be at least 1, got runs=" + runs + ", threads=" + threads,
        invalid.getMessage());
  }
}
