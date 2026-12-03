# D1 forced-failure scenarios

Both use a temporary copy of `data/` (never the real data):

- **broken-io**: a directory named `data/LINE_C_shift99.log` is added, so opening it throws `IOException`.
- **broken-line**: line 30 of `LINE_B_shift07.log` is changed to `LINE_B,LINE_B-S7-30,STANDARD,1O7`
  (letter O instead of zero), so `Long.parseLong` throws `NumberFormatException` inside a worker.

| Scenario | Before the fix (commit 416c439) | After the fix |
|---|---|---|
| broken-io | prints "could not read ...", then a full report; exit code 0 | `TallyFailedException: Failed to tally shift log data\LINE_C_shift99.log`, no report; exit code 1 |
| broken-line | worker dies, the report prints grand 819292 (2965 short) and held 73504 (311 short) as if correct; exit code 0 | `TallyFailedException ... LINE_B_shift07.log` caused by `NumberFormatException: "1O7"`; exit code 1 |
| broken-line, `stress 20 16` | n/a | 20/20 runs counted as failed with the file named; readers 3000/3000 |
