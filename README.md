# Nsawam Cannery: Nightly Production Tally

The night job that reads the day's shift logs, one file per production line per shift, and totals
the shippable cases each line produced, with quality-hold cases counted apart because held stock
cannot ship yet.

The inherited version gave wrong totals under load, crashed now and then, and leaked open files.
This repository holds the rescued version: correct under load, with every failure either fixed or
reported, and a structure that makes the coming **rework** runs impossible to add halfway.

- **[DIAGNOSIS.md](DIAGNOSIS.md)**: what was wrong and why (committed before any code change), the
  before-and-after evidence, the design notes, and the improvement.
- **[evidence/](evidence/)**: raw stress-harness output for every step (see below).

## Requirements

JDK 21 or later and Maven 3.9+. Sample data is already in `data/`. Run every command from the
repository root, because the job reads `data/` from the current folder.

## Build, run, test

```bash
mvn compile                     # build
mvn test                        # 111 unit and integration tests, including repeated concurrency tests
mvn verify                      # the tests, then fails the build below 100% coverage (target/site/jacoco)

# run the night job once: the line totals, then the reconciliation
java -cp target/classes com.nsawam.cannery.cli.BatchTally run

# stress: runs the whole job many times and compares each result with the known answer
java -cp target/classes com.nsawam.cannery.cli.BatchTally stress           # 200 runs, 16 threads
java -cp target/classes com.nsawam.cannery.cli.BatchTally stress 500 8     # runs, then threads

# regenerate the sample data (optional: rewrites data/ and data/EXPECTED.txt identically)
java -cp target/classes com.nsawam.cannery.cli.BatchTally generate
```

### Exit codes of `run`

| Code | Meaning | What to do |
|---|---|---|
| 0 | Every record read was counted. | Nothing. |
| 2 | Totals printed, but some lines were **excluded**; the report starts with `RECONCILIATION FAILED` and lists each one as `file:line`. | Fix the listed lines and re-run before relying on the totals. |
| 1 | A shift log could not be read at all; **no totals are printed**. | Check the named file, then re-run. |

## Layout

```
src/main/java/com/nsawam/cannery/
  cli/       TallyCommands: the commands and exit codes, wiring everything together;
             BatchTally: main only
  domain/    ProductionRun (sealed) with StandardRun and QualityHoldRun records
  parsing/   ShiftLogFormat: the text form of a log line, both ways
  io/        finding and opening shift logs (with open/close counting)
  tally/     ProductionTally (thread-safe totals), ShiftLogReader, TallyJob (parallel), results
  report/    the morning report and the stress summary
  stress/    the stress harness and the answer key (EXPECTED.txt)
  samples/   the sample-log generator
evidence/
  before/          the starter, unchanged: wrong, crashing, leaking
  after-D5 ... D3  after each concurrency/IO fix, one defect per commit
  after-D1/        forced-failure scenarios (corrupt line, unreadable file), old vs new build
  after/           final stress set and timing (1 to 16 threads)
  after-D7/, after-refactor/   sealed types: REWORK compile check, generator byte-for-byte check
  tests/           test and coverage summary, the coverage check failing when a test is removed,
                   and tests failing when a fixed defect is put back
  improvement/     reconciliation on a clean night, a corrupt line, a REWORK line, an unreadable file
```

## Adding a new kind of run (for example, rework)

1. Add `record ReworkRun(...) implements ProductionRun` with its own validation, and list it in
   `ProductionRun`'s `permits`.
2. Compile. The build fails at every `switch` that must decide how rework is counted or written
   (`ProductionTally.record`, then `ShiftLogFormat.format`). Handle each one; do not add a `default`.
3. Add its text name to `ShiftLogFormat.parse`. Until you do, rework lines are listed as excluded
   records in the reconciliation, never silently dropped.
4. Add tests next to the existing ones in `ShiftLogFormatTest` and `ProductionTallyTest`.
