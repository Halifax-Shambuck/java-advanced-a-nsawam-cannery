package com.amalitech.cannery.stress;

/** How hard to push the job: how many full tallies to run, on how many threads each. */
public record StressSettings(int runs, int threads) {

  public StressSettings {
    if (runs < 1 || threads < 1) {
      throw new IllegalArgumentException(
          "runs and threads must be at least 1, got runs=" + runs + ", threads=" + threads);
    }
  }
}
