# DIAGNOSIS: Nsawam Cannery nightly production tally

Written after running the starter and its stress mode, and committed **before any code change**.
Raw outputs are in `evidence/before/`. The correct answer was checked independently of the Java
code (`evidence/expected-totals.txt`, computed with `awk`): LINE_A 272569, LINE_B 275978,
LINE_C 273710, grand 822257, held 73815 cases, 740 held runs. All 9,000 records in `data/` are
well-formed (checked with a regex), so every failure below comes from the code, not the data.

## 1. What I observed

| Command | Wrong runs | Runs with a crashed worker | Readers opened / closed |
|---|---|---|---|
| `stress 200 16` (run 1) | 200 / 200 | 32 | 30000 / **0** |
| `stress 200 16` (run 2) | 200 / 200 | 37 | 30000 / **0** |
| `stress 200 16` (run 3) | 200 / 200 | 31 | 30000 / **0** |
| `stress 500 8` | 499 / 500 | 68 | 75000 / **0** |
| `stress 200 2` | 199 / 200 | 16 | 30000 / **0** |
| `stress 50 1` | **0** / 50 | 0 | 7500 / **0** |
| `run` x3 (8 threads) | 3 / 3: grand 731338, 681109, 688600 | 20-31 `ConcurrentModificationException` traces each | n/a |

What this tells me:

- **Deterministic:** the reader leak. Every reader ever opened stays open (`closed: 0`), even on 1 thread.
- **Load-only:** wrong totals, wrong held-run counts and crashes. With 1 thread, 50 out of 50 runs are
  correct; with 2 threads almost every run is wrong. The defects need two threads touching the same
  data at the same time.
- **Intermittent:** the wrong numbers differ on every run (e.g. grand 660289, 787533, 810134 ...), and
  sometimes one figure is right while another is wrong in the same run (run 2: held cases correct,
  notes 650 / 740). That is the signature of races decided by thread scheduling, not of a fixed logic error.
- **The crash** is always `java.util.ConcurrentModificationException` at `BatchTally.addWarning`
  (line 62), raised from `processFile` (line 52): 89 traces across three plain runs, and no other
  exception type.
- **Wrong runs far outnumber crashed runs** (200 wrong vs ~33 crashed). So most wrong totals come
  from silent lost updates, not crashes.
- **The harness under-counts crashes.** A pool thread that dies can signal "finished" to the pool
  before its uncaught-exception handler runs, so `awaitTermination` returns and the crash is counted
  against the next run or not at all. The "crashed" column is a lower bound.

## 2. Defects, root causes and mechanisms

### D1: task failures are lost and partial totals are reported as final (lines 55-56, 71)
- **Mechanism:** `pool.execute(() -> processFile(f))` gives the caller no handle on the task. When a
  task throws (here the `ConcurrentModificationException` from D4), the worker thread dies, the
  exception goes to the default handler (a stack trace on stderr, or a counter in stress mode), and
  **the rest of that file is never read**. `tally()` does not know and returns totals anyway.
  Separately, `catch (IOException e) { System.out.println(...) }` skips a whole unreadable file and
  continues: the night's report silently leaves that file out.
- **Why intermittent:** it only happens when another defect throws, which only happens under load (D4).
- **Risk:** the report looks complete but is missing records, and nothing in it says so. This is the
  "off by a few cases" that nobody can explain.

### D2: lost updates on the per-line totals (line 49)
- **Mechanism:** `totals.put(key, totals.getOrDefault(key, 0L) + value)` is a read-modify-write in
  three steps (read, add, write) on a plain `HashMap`. Two threads read the same old value, both add,
  and the second write overwrites the first, so one record's cases disappear. `HashMap` is also
  not safe for concurrent writes at all (its internal table can be corrupted while it is being
  built or resized). Declaring the field `final` does not help: `final` fixes the *reference*, not the
  contents of the map.
- **Why intermittent / load-only:** the loss needs two threads to interleave in the few nanoseconds
  between the read and the write, for the same line. Only 3 keys exist (LINE_A/B/C), so with 16 threads
  collisions are very common; with 1 thread they are impossible.
- **Risk:** shippable cases under-reported to the morning shift; planning, dispatch and stock records
  are based on wrong numbers.

### D3: lost updates on held cases (line 51)
- **Mechanism:** `heldCases = heldCases + value` is the same read-modify-write on a plain `long`
  field shared by all threads. There is also no visibility guarantee: without synchronisation the
  Java memory model allows a thread to work with a stale value of the field.
- **Why intermittent:** same timing window as D2; held records are only ~8% of records, so collisions
  are rarer, which is why "held cases" is sometimes right while other figures are wrong.
- **Risk:** **food safety.** Quality-hold stock must not ship. If the held total is lower than what is
  actually on hold, the plant believes less stock is held than really is, and reconciling the
  warehouse against the report will "find" held cases that look like shippable stock.

### D4: unsafe held-run notes list: lost notes, duplicates, and the crash (lines 60-66)
- **Mechanism:** three problems on one `ArrayList` shared by all threads:
  1. **Check-then-act race:** `addWarning` checks "is this note already present?" and then adds; another
     thread can add between the check and the act, which allows duplicates.
  2. **Unsafe `add`:** `ArrayList.add` does `elementData[size] = e; size = size + 1` without
     synchronisation. Two threads can write the same slot (a note is lost) or race on growing the
     internal array.
  3. **Iterating while another thread modifies:** the `for (String w : warnings)` loop uses an iterator
     that checks a modification counter. When another thread adds during the loop, the iterator throws
     `ConcurrentModificationException`. **This is the crash.**
  The duplicate check is also a linear scan, O(n²) over the night.
- **Why intermittent:** it needs one thread to iterate while another adds. More threads and more held
  runs make it more likely; with 1 thread it never happens.
- **Risk:** the morning shift's list of held runs is incomplete (only 413 of 740 notes in one run), so
  held stock can go unflagged. Each crash also triggers D1 and silently drops the rest of a file.

### D5: log readers are never closed: file-handle leak (line 40)
- **Mechanism:** `processFile` opens a `BufferedReader` over a `FileReader` and never calls `close()`,
  on either the normal path or the error path. Each open file holds an operating-system file
  descriptor. The OS allows a process only a limited number. The descriptor is released only if the
  garbage collector happens to clean up the abandoned reader object, which is not guaranteed and not timely.
- **Why it appears "after a while":** the leak is **deterministic** (every file, every run), but it only
  becomes visible once enough handles have accumulated, faster than GC frees them, to reach the OS
  limit. That is the "too many open files" after the job has run for a while.
- **Risk:** the whole job halts, so no report at all. Loud, but it stops the business process.

### D6: the executor's shutdown result is ignored (lines 70-73)
- **Mechanism:** `awaitTermination(1, MINUTES)` returns `false` if tasks are still running after the
  timeout. The return value is ignored, so `tally()` would sum `totals` while workers are still
  writing (a partial, racing read). Also, if `listData()` throws, `shutdown()` is never called and
  the pool's threads stay alive.
- **Why load-only:** only happens when the job takes more than a minute, i.e. a slow disk, a big day or
  a busy server. Not seen with this data set, but nothing prevents it.
- **Risk:** on a heavy night, an unfinished report is printed as final.

### D7: unknown run types are silently dropped (lines 48-53)
- **Mechanism:** `if STANDARD ... else if QUALITY_HOLD ...` has no `else`. Any other type, including
  the planned **REWORK** runs or a typo, is ignored with no error. Run types are raw strings, so the
  compiler cannot help.
- **Why it matters now:** deterministic the moment a REWORK line appears. This is exactly how "past
  changes quietly broke the counting".
- **Risk:** rework output vanishes from the report without anyone noticing.

## 3. Ranking by risk to this business

| Rank | Defect | Why this rank |
|---|---|---|
| 1 | **D3 + D4: held stock under-reported** | Food-safety and recall risk. Held stock that is missing from the held total or the held-run list can be treated as shippable. Silent. |
| 2 | **D1: lost failures, partial totals reported as complete** | Turns every crash into a silently wrong report. It is why nobody trusts the numbers, and why the team re-counts by hand. |
| 3 | **D2: lost updates on line totals** | Wrong every run under load; silent; corrupts the main figure the morning shift uses. |
| 4 | **D7: unknown types dropped** | Not active today, certain to bite when REWORK arrives. Silent. |
| 5 | **D5: reader leak** | Deterministic and eventually stops the job, but **loud**: someone notices immediately. |
| 6 | **D6: shutdown result ignored** | Needs an unusually slow night to happen. |

**Most dangerous for Nsawam Cannery:** the silent under-reporting of quality-hold stock (D3 with D4,
made invisible by D1). A canning plant's worst outcome is not a missing report, but a report that
looks right while held product is counted wrongly and could ship. Loud failures (D5) cost a morning;
silent ones can cost a recall.

## 4. Fix plan (one defect per commit, stress re-run after each)

1. D5: try-with-resources around the reader (NIO.2 `Files.newBufferedReader`).
2. D4: notes in a concurrent set (`ConcurrentHashMap.newKeySet()`), with no list scan.
3. D2: `ConcurrentHashMap.merge(line, cases, Long::sum)`: atomic per key.
4. D3: `LongAdder` for held cases.
5. D1: `submit` + `Future.get()`, so task failures are raised with the file name, never swallowed.
6. D6: try-with-resources on the `ExecutorService`, so the pool always shuts down and finishes before reading.
7. D7: a sealed `ProductionRun` hierarchy with an exhaustive `switch` (no `default`).

Evidence after each fix, design notes and the improvement are added to this file as the work proceeds.

---

*Sections 1-4 above were committed before any code change (commit `ef5078b`). Everything below was
added after the fixes.*

## 5. Evidence: before and after, one fix at a time

Each fix was its own commit, and the stress harness was re-run after every one (`stress 200 16` three
times, `stress 200 2`, `stress 50 1`). Raw output is in `evidence/<folder>/`. Each fix moved exactly
the number it targeted, which ties every change in the results to one cause.

| Step | Commit | Fix | Wrong runs, 200x16 (x3) | Crashed runs | Readers opened / closed | Evidence |
|---|---|---|---|---|---|---|
| Before | `8ad8654` | none | 200 / 200 / 200 | 32 / 37 / 31 | 30000 / **0** | `before/` |
| D5 | `7a1e923` | try-with-resources on the reader (NIO.2 `Files.newInputStream`) | 200 / 200 / 200 | 36 / 51 / 39 | 30000 / **30000** | `after-D5/` |
| D4 | `ce2c44b` | notes in `ConcurrentHashMap.newKeySet()` | 200 / 200 / 200 | **0 / 0 / 0** | balanced | `after-D4/` |
| D2 | `5c54a82` | `ConcurrentHashMap.merge(line, cases, Long::sum)` | **96 / 108 / 112** | 0 | balanced | `after-D2/` |
| D3 | `416c439` | `LongAdder` for held cases | **0 / 0 / 0** | 0 | balanced | `after-D3/` |
| D1 | `2a4e7ac` | `submit` + `Future.get()` + `TallyFailedException` | 0 | 0 | balanced | `after-D1/` |
| D6 | `4916fd5` | executor in try-with-resources | 0 | 0 | balanced | `after/` |

Notes on reading the table:

- **After D5** readers balance *even in runs where workers crashed*: try-with-resources closes on the
  exception path too. Wrong totals are untouched, as expected.
- **After D4** the crashes stop and held-run notes are 740 in every run, but the grand total is still wrong.
- **After D2** every remaining wrong run is wrong *only* in held cases. That isolates D3.
- **After D3** all runs are correct, and `run` matches an independent `awk` total of the data exactly.
- **D1** cannot show up in the clean stress data, so it was proven with deliberately broken *copies* of
  the data (`after-D1/SCENARIOS.md`). With one corrupt digit (`1O7`) the old build printed a report
  **2,965 shippable and 311 held cases short and exited 0**; the new build refuses to report, names the
  file, and exits 1. With an unreadable file the old build printed "could not read" and a full report;
  the new one stops.
- **D6:** once D1's `get()` loop waited for every task, D6 could no longer produce a wrong number. The fix
  removes the ignored one-minute timeout and guarantees shutdown on every exit path.

**Final run (`evidence/after/`):** `stress 500 16` x3, `500 8`, `200 2`, `50 1`: **2,250 runs, 0 wrong,
0 crashed, 337,500 readers opened and 337,500 closed.** The same holds after the refactors
(`after-D7/`, `after-refactor/`) and after the improvement (`improvement/`).

**Not serialised (`evidence/after/timing.txt`, `stress 300 <threads>`, 8-core machine):**

| Threads | 1 | 2 | 4 | 8 | 16 |
|---|---|---|---|---|---|
| Seconds (two runs) | 44.0 / 39.1 | 21.2 / 24.0 | 15.3 / 17.1 | 12.8 / 13.0 | 11.2 / 15.1 |

16 threads are about 3.5x faster than 1, and every run is correct. No lock is shared across the whole tally.

**The tests have teeth (`evidence/tests/`):** 111 JUnit tests, and `mvn verify` fails below 100%
statement and branch coverage (removing a single test makes it fail). With D2 or D3 deliberately
put back into `ProductionTally`, the repeated concurrency test fails **20 out of 20** times (for
example, expected 28800 but was 26624).

## 6. Design notes

### Why each tool, and the alternative I rejected

| Defect | Chosen | Rejected alternative | Why |
|---|---|---|---|
| D2 line totals | `ConcurrentHashMap.merge` | `synchronized` around the update, or `Collections.synchronizedMap` | `merge` is atomic **per key** and does not block threads working on other keys. A single lock would make 16 threads take turns, which is the "serialised so it barely runs" the brief rejects. |
| D3 held cases | `LongAdder` | `AtomicLong`, `synchronized` | Both atomics are correct. `LongAdder` spreads contended adds over several cells, so it scales better when many threads add. Its `sum()` is only exact when nobody is adding, and here it is read once, after every task has finished. `AtomicLong` would be right if the value were needed mid-run. |
| D4 held-run notes | `ConcurrentHashMap.newKeySet()` | `Collections.synchronizedList` + `synchronized` check-then-add | `Set.add` is an atomic "insert if absent", so the check-then-act race cannot happen. It never throws `ConcurrentModificationException`, and the duplicate check is O(1) instead of an O(n) scan under a global lock. |
| D5 leak | try-with-resources | `finally { reader.close(); }` | Same effect, but the compiler writes the `finally`, closes in reverse order, and keeps the real exception if `close()` also fails. |
| D1 lost failures | `submit` + `Future.get()` + domain exception | `Thread.setDefaultUncaughtExceptionHandler`, or logging and continuing | A handler only *observes* that a thread died; the job still prints a total. `get()` hands the failure back to the code that is about to report, so it can refuse to. Logging and continuing is exactly the original bug. |
| D6 lifecycle | `try (ExecutorService pool = ...)` (Java 19+) | `shutdown()` + `awaitTermination(timeout)` with the result checked | `close()` waits for every task with no timeout to tune, and runs on every exit path. |

**Concurrent tools vs. confinement.** The other sound design is *confinement*: each task tallies its own
file into a private result, and the main thread adds the results together after `Future.get()`, with no
shared mutable state at all. I chose the concurrent tools for this lab because each one fixes exactly
one defect in its own commit, which makes the before-and-after evidence traceable. Confinement would be
the natural next step if the tally grew more complex. The structure supports it: `ShiftLogReader.readInto`
already takes the tally it writes to.

### How the structure makes rework runs impossible to miss

1. **Closed set of run kinds.** `ProductionRun` is a `sealed interface permits StandardRun, QualityHoldRun`.
   Each kind is a `record` that validates itself in its compact constructor.
2. **No `default` anywhere a run kind is handled.** The two places that must know every kind use
   exhaustive pattern `switch`es: `ProductionTally.record` (counting) and `ShiftLogFormat.format` (text name).
3. **Proof, not a promise** (`evidence/after-refactor/rework-compile-check.txt`): adding `ReworkRun` to
   `permits` makes `javac` fail with *"the switch statement does not cover all possible input values"* at
   `ProductionTally.record`. Once that is handled it fails again at `ShiftLogFormat.format`. The compiler
   walks the developer to every place that needs a decision about rework.
4. **Before the code supports it, rework data cannot vanish.** `ShiftLogFormat.parse` is the only place
   that maps text to a kind, and an unknown type is rejected, never skipped. A `REWORK` line today appears
   in the report as an excluded record with its `file:line` (`evidence/improvement/rework-line.txt`),
   instead of being dropped silently as it was before (`evidence/after-D7/rework-line-before.txt`).

So adding rework means: one record (`ReworkRun`) with its own counting rules, one `case` in `record`, one
`case` in `format`, one `case` in `parse`. The compiler forces the first three; the reconciliation
report exposes the fourth if it is forgotten.

### Structure

One 200-line class did seven jobs. It is now seven packages with one reason to change each: `domain`
(run kinds), `parsing` (the text format), `io` (finding and opening logs), `tally` (counting in
parallel), `report` (what the plant reads), `stress` (proof under load), `samples` (sample logs), plus
`cli`, which only wires them together (`TallyCommands` returns the exit code; `BatchTally` only passes
it to `System.exit`). Constructors only assign fields; collaborators are passed in
(`ShiftLogReader` depends on the `LogOpener` interface, so tests can make opening fail). The reader
counters that were `static` globals are now instance state. `TallyResult` is an immutable record with
defensive copies, because a `final` reference to a live concurrent map would not be enough. The output of
`run` is unchanged line for line, and `generate` reproduces the original data files byte for byte
(`evidence/after-refactor/generate-vs-original-data.txt`).

## 7. Improvement beyond the brief: nightly reconciliation

**What it does.** Every night the report ends with a line such as:

```
Reconciliation: 9000 records read = 8260 standard + 740 quality-hold + 0 rejected
All records accounted for.
```

A line that cannot be counted (a typo, a truncated line, or a run type the code does not support yet,
such as REWORK) is **set aside, not fatal and not dropped**. The totals print under a banner that
cannot be missed, the line is listed with its `file:line`, and the job exits with code **2** so the
scheduler flags the morning:

```
RECONCILIATION FAILED: 1 records excluded from the totals below
...the usual totals...
Reconciliation: 9000 records read = 8259 standard + 740 quality-hold + 1 rejected
  excluded data\LINE_B_shift07.log:30: invalid record 'LINE_B,LINE_B-S7-30,STANDARD,1O7': ...
```

A log that cannot be read at all still stops the job (exit **1**), because then nobody knows how much is
missing (`evidence/improvement/unreadable-log.txt`).

**Why it matters to this business.** The team re-counts by hand because nothing in the old report showed
that every record was counted. Fixing the races makes the numbers right; the reconciliation makes it
*visible* that they are right, every morning, without anyone recounting. It also answers the plant
manager's second worry directly: if rework lines start appearing before the code is ready, they show up
by file and line instead of vanishing (`evidence/improvement/rework-line.txt`). One bad line no longer costs
the whole report, and it is never silently swallowed.

**Why this is not hiding a failure.** The failure is reported three ways: a banner above the totals, the
exact location, and a non-zero exit code. The stress harness treats any run with a rejected record as
wrong (`StressHarnessTest.aRunWithRejectedRecordsIsWrongEvenIfTotalsMatch`). The read count comes from the
reader, independently of the counters, so a future change that drops a line without counting it breaks the
equation and prints `RECONCILIATION FAILED: N records read but M accounted for`.

## 8. Live review: putting a defect back

| Defect put back | Prediction for `stress 200 16` |
|---|---|
| D5 (no try-with-resources) | All runs correct; `closed` is far below `opened`. Deterministic: also on 1 thread. |
| D4 (`ArrayList` + scan) | Crashed runs return (`ConcurrentModificationException`), notes below 740, and with D1 fixed each crash is a *failed run naming the file*, not a silent wrong total. |
| D2 (`HashMap` get + put) | Most runs wrong with grand total *below* 822257, never above; held cases correct; no crashes. Zero wrong runs on 1 thread. |
| D3 (`long` field) | Some runs wrong in held cases only (held records are about 8% of lines, so less often than D2). |
| D1 (`execute`, swallowed `IOException`) | Clean data: no visible change. With an unreadable log: a full-looking report and exit 0, with that log silently missing. (A corrupt *line* is now handled by the reconciliation, not D1.) |
| D7 (string `if/else`, no `else`) | Clean data: no change. A REWORK line disappears from the totals and the reconciliation shows `records read` greater than `accounted for`. |
