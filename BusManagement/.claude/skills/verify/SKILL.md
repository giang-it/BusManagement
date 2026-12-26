---
name: verify
description: Drive the real BusManagement app against real MySQL to verify a change end-to-end. Use when verifying any change to controllers, services, repositories, or templates — this project's convention is that every phase is proven by driving the app, not by running tests.
---

# Verify BusManagement by driving the real app

This project's standard (see `docs/development/THESIS_ROADMAP.md` Section 8 — every
phase entry) is: **a change is verified by driving the running app against real
MySQL**, not by `mvnw test`. Follow that.

## ⚠️ Never use the `demo` profile

`-Dspring-boot.run.profiles=demo` runs `ddl-auto=create-drop` **and**
`DataInitializer.deleteAll()` — it **wipes the real `busmanagement` database**.
The historical dataset is the foundation of Phase 5-7. Always verify on the
**default** profile, which persists data and seeds nothing.

## ⚠️ Since route pairs CT8 (2026-11-25), starting the app WRITES to the DB

`application.properties` has `dispatch.nightly.enabled=true`. The nightly job
(`NightlyDispatchService`) then runs once on `ApplicationReadyEvent` (catch-up) and
again at 01:00. It closes every trip that has run, with simulated tickets, through
the FSM, so the odometers move. It also cancels past pending trips, extends the
regular timetable to D+45 (about two minutes when the range is empty), and creates or withdraws `PENDING_APPROVAL` forecast loops.
So **merely booting the app writes**. Every read-only run on the real DB must pass
`-Ddispatch.nightly.enabled=false`, as the launch command below does.
- **On a clone**, leave the flag on only when the job itself is what you verify.
- **The "Chạy ngay" button** (`POST /admin/analytics/recommendation/nightly-run`)
  runs the job even when the flag is off. Do not press it on the real DB.
- **`mvnw test`** never runs the job: the test properties set the flag to false.

## Launch

```bash
# from the Maven dir (the inner BusManagement/, where pom.xml lives)
# -Ddispatch.nightly.enabled=false: read-only — no catch-up run of the nightly job (see above)
nohup ./mvnw -o spring-boot:run \
  -Dspring-boot.run.jvmArguments="-Dserver.port=8099 -Ddispatch.nightly.enabled=false" > /tmp/app8099.log 2>&1 &
```

Boot takes ~20s. Poll rather than sleep blindly:

```bash
for i in $(seq 1 40); do
  code=$(curl -s -o /dev/null -w "%{http_code}" --max-time 3 http://localhost:8099/admin/buses)
  [ "$code" = "200" ] && { echo "UP"; break; }; sleep 2
done
```

Port 8099 is this project's convention (nothing sets `server.port`; the default
would be 8080). Confirm the JVM you are testing is *yours* — a stale instance on
8099 running pre-change code will silently fake your result:

```bash
netstat -ano | grep ":8099.*LISTENING"     # PID must match your run's log
```

Stop with `taskkill //F //PID <pid>`.

## MySQL

The client is **not on PATH**:

```bash
MYSQL="/c/Program Files/MySQL/MySQL Server 8.0/bin/mysql.exe"
"$MYSQL" -uroot -pgiangmysql -N -e "SELECT COUNT(*) FROM busmanagement.buses;" 2>/dev/null
```

`2>/dev/null` drops the "password on command line is insecure" warning.
Tests use a separate `busmanagement_test` DB (Phase 0), so `mvnw test` is safe.

**Snapshot before, restore after.** The default profile means your test rows are
permanent. Record counts first, clean up through the app afterwards, and diff:

```bash
"$MYSQL" -uroot -pgiangmysql -N -e "
SELECT 'buses',COUNT(*) FROM busmanagement.buses
UNION ALL SELECT 'drivers',COUNT(*) FROM busmanagement.drivers
UNION ALL SELECT 'trips',COUNT(*) FROM busmanagement.trips
UNION ALL SELECT 'incidents',COUNT(*) FROM busmanagement.incidents
UNION ALL SELECT 'users',COUNT(*) FROM busmanagement.users;" 2>/dev/null
```

## Write paths: drive a clone, not the real database

For any probe that **writes** (create/update/delete, approvals, crafted POSTs), do not
touch `busmanagement`. Clone it into the test schema and point a second JVM there —
same code, same data, zero risk. Used for defects #21–#25 on 2026-09-19.

```bash
MYSQL="/c/Program Files/MySQL/MySQL Server 8.0/bin/mysql.exe"
DUMP="/c/Program Files/MySQL/MySQL Server 8.0/bin/mysqldump.exe"
"$DUMP" -uroot -pgiangmysql --default-character-set=utf8mb4 --single-transaction busmanagement > /tmp/real.sql 2>/dev/null
"$MYSQL" -uroot -pgiangmysql -e "DROP DATABASE IF EXISTS busmanagement_test; CREATE DATABASE busmanagement_test CHARACTER SET utf8mb4;" 2>/dev/null
"$MYSQL" -uroot -pgiangmysql --default-character-set=utf8mb4 busmanagement_test < /tmp/real.sql 2>/dev/null

nohup ./mvnw -o spring-boot:run -Dspring-boot.run.jvmArguments="-Dserver.port=8098 \
  -Dspring.datasource.url=jdbc:mysql://localhost:3306/busmanagement_test?sessionVariables=foreign_key_checks=0" \
  > /tmp/app8098.log 2>&1 &
```

This clone JVM keeps the nightly job on, so its catch-up run writes to the
**clone** as soon as it boots. That is what you want when the job is under test.
Otherwise add `-Ddispatch.nightly.enabled=false`, or the clone drifts away from the
real DB before your first request. On 2026-11-25 the first boot on the clone
`busmanagement_ct8` closed 89 trips.

Three checks before believing a result from the clone: (1) row counts + a checksum over
`trips` match the real DB right after the restore — use `CHECKSUM TABLE` (or `SUM(CRC32(...))` over the
columns), **not** `MD5(GROUP_CONCAT(...))`: `group_concat_max_len` defaults to 1,024 characters, so such
an MD5 silently covers only the first rows (found 2026-11-25; the earlier `snap.sh` had this flaw). A
change that adds a column changes `CHECKSUM TABLE` of that table — compare a CRC over the old columns; (2) `information_schema.processlist`
shows the new JVM's pool on `busmanagement_test` and **none** on `busmanagement`;
(3) the real DB's snapshot is identical at the end. Do not pass the `demo` profile
here either — the datasource override is a JVM arg, and a typo in it would wipe the
real schema. The next `mvnw test` recreates `busmanagement_test` (create-drop), so the
dirty clone needs no cleanup — but it also means the sandbox is gone after a test run.

**Old code vs new code on the same data** (a change that must leave some pages "identical"): add a
worktree at `HEAD` (`git worktree add --detach <scratchpad>/headwt HEAD`), run it on port 8097 against the clone
with `-Ddispatch.nightly.enabled=false`, save the pages, stop it, run the working tree on 8098 against the same
clone (job off), save the same pages, and diff their text (strip tags; mask `HH:mm dd/MM/yyyy` stamps and fit
times). Check `CHECKSUM TABLE` between the two runs. Remove the worktree afterwards (`git worktree remove`). Used
for Phase 9 P9-4 (2026-12-02): without refusal rows the four forecast-driven pages matched number for number.

**Several nights in a few minutes** (Phase 9 P9-6): with a fresh clone in `busmanagement_test` and no app running on
it, `./mvnw -o test -Dtest=NightRehearsalTest -Drehearsal=true` shifts the clock — four nights from tomorrow, three
nights off, a catch-up, one more night — calling the nightly job's customer, closing and timetable steps, and checks
every slot after each night (prints `REHEARSAL` lines; 0 violations expected). It writes to the clone, so re-clone
before each run. The 10-second job still runs on the real clock meanwhile and may add a few pending extras
(since LD-12, 2026-12-25, also whole round trips with a bus): an artefact of the shifted clock. The forecast loops are not part of it.

**Reading `docs/development/route_pairs_research/ct3_check_new_history.sql` on live data:** it was written for the
generated history. Since the regular timetable (CT6) a driver also rides as assistant or co-driver, so its
`driver_location_violations` (driver role only) counts valid chains — follow every role instead (union of
`driver_id`, `assistant_id`, `trip_co_drivers`; 0 breaks on 2026-12-03). Its eight-hour column groups trips without a
driver under NULL, and `extra_on_cancelled_slot` counts expired pending extras that closing cancels. `status_violations`
counts every future trip. The bus columns apply as they are.

## Drive it

Admin CRUD is Thymeleaf forms; **deletes are `GET`**. Success/failure surfaces as
a **flash message rendered on the page after a 302** — that rendered text is your
evidence, so read the page, not just the status code.

```bash
jar=$(mktemp)
curl -s -c $jar -b $jar -o /dev/null http://localhost:8099/admin/buses   # prime session
curl -s -c $jar -b $jar -o /dev/null http://localhost:8099/admin/buses/delete/21
curl -s -c $jar -b $jar http://localhost:8099/admin/buses | grep -oiE "Lỗi: [^<>]*|[^<>]*thành công[^<>]*" | head -1
```

Entry points (verified against the `@RequestMapping`s, not guessed):

| Path | Notes |
|---|---|
| `/admin/buses` `/admin/drivers` `/admin/routes` `/admin/stations` `/admin/incidents` | CRUD: `/create`, `/edit/{id}` (POST), `/delete/{id}` (**GET**) |
| `/admin/dispatch` | Dispatch board |
| `/admin/dashboard` | Main dashboard (`AdminController`) |
| `/admin/analytics` | Renders `dashboard-analytics.html` — **the path is not `/admin/dashboard-analytics`** (that 404s) |
| `/admin/trip-management/trips` | Trip list + `/create`, `/edit/{id}`. `trip-management` is the documented anti-pattern controller |
| `/admin/trips/pending` | Pending-approval queue (`AdminTripController`) |
| `/api/admin/trips/available-resources` | JSON: `{buses, drivers, assistants}` for a window. `assistants` ⊇ `drivers` (no 8h cap on that role) |
| `/admin/bookings/counter` | Counter sale (Phase 9 P9-2). GET `?routeId=&date=`; POST `routeId`, `slotStart` (ISO, whole hour, e.g. `2026-12-06T18:00`), `quantity`, optional `customerName`/`customerPhone`. **Writes** `bookings` and `trips.tickets_sold` — drive it on a clone. Flash classes: `alert-success` / `alert-warning` (refused) / `alert-danger` |
| `/admin/analytics/slot-outcomes` | Slot outcomes (Phase 9 P9-5). GET `?days=7` or `30` (other numbers → 7; a non-number → 400). Read-only — safe on the real DB. Cross-check rows with SQL grouping `COMPLETED` trips by route, date, hour plus the slot's `REFUSED` booking rows |

**Don't assume a controller's `@RequestMapping` base is itself a page** — all of
these 404: `/admin/trips`, `/admin/trip-management`, `/admin/trips/create`. Only
the sub-paths above are mapped. Probe with curl before believing a route.

Optional FK fields bind empty-string → `null` via `DomainClassConverter`
(`--data-urlencode "trip="`). `Driver`'s PK is `userId` (`@MapsId`), not `id`.

## Gotchas that cost real time

- **Fresh cookie jar per probe.** With a shared session a pending flash leaks into
  the *next* request and makes an unrelated step look like it failed. This faked a
  bug once — isolate, or you will chase it.
- **Don't `curl -L` after a POST.** It replays the method and returns a bogus 405
  even though the write succeeded. Check `%{redirect_url}`, then GET separately.
- **`mvnw compile` proves little here**, but the context-load test *is* a real
  signal for **derived queries**: Spring Data resolves method names when building
  the repository bean, so a bad property path (`existsByDriverUserId` against
  `@MapsId`) fails as `PropertyReferenceException`. Green context = names valid.
  It still says nothing about behaviour — go drive it.
- **Log spam — fixed 2026-08-13, defect #4.** The 10-second extra-trip job used to
  print `[AI] Chuyến #N: …` (prefix `[Job 10 giây]` since 2026-12-26) every 10s while idle and drown real output. Those four
  scan-path lines are now `log.debug` (`TripService` uses `@Slf4j`), so the default
  run is quiet. To get them back while debugging the scheduler:
  `-Dlogging.level.giang.com.BusManagement.service.TripService=DEBUG`. The eight
  event lines in that class stayed visible (`info`/`warn`). `grep` the log for
  `TemplateProcessingException|SpelEvaluationException|PropertyReferenceException`
  rather than reading it.
- **Driving-hour probes: a future-dated departure reads 0 h for everyone.**
  `sumDrivingHours()` adds the mock `Driver.totalDrivingHours24h` baseline **only
  when the date being asked about is today**, and on current data every
  non-terminal trip sits in July–August. So any probe that compares "who is over
  their hour budget" on a *tomorrow* departure gets `0 h` for all 33 drivers and
  passes vacuously. Measured 2026-09-11 on a 30 h route: departing **today** →
  `drivers=20` vs `assistants=31`; departing **tomorrow** → `31/31`, difference
  zero. Pick a departure **today**, or create a real trip on the target date
  first. This same omission produced a wrong claim in the 2026-08-13 re-audit of
  defect #2.
- **Python here is Windows Python, not MSYS.** A `/tmp/...` path passed as a
  *command-line argument* gets mangled to a real Windows path by MSYS and works;
  the same string written **inside** the script resolves against the drive root
  and fails with `FileNotFoundError`. Pipe the file through stdin instead. Also
  set `PYTHONIOENCODING=utf-8` or printing Vietnamese dies on `cp1252`.
  The same conversion hits a **URL path** passed as an argument: `python drive.py page /admin/buses`
  reaches Python as `C:/Program Files/Git/admin/buses`. Prefix the command with `MSYS_NO_PATHCONV=1`
  (2026-12-18, #39 verify).
- **Vietnamese form values from Git Bash `curl` are not UTF-8.** `--data-urlencode "customerName=Đoàn"`
  sends the console code page; Tomcat answers **400** (`InvalidParameterException: Character decoding
  failed`) and logs an `ERROR` line. Encode the bytes yourself:
  `python -I -B -c "import urllib.parse;print(urllib.parse.quote('Đoàn du lịch'))"` and pass the result with
  `--data`. Browsers send UTF-8, so this is a probe artefact, not an app bug (found 2026-12-02, P9-2). The
  `mysql` client shows the stored text as mojibake too — check `HEX(col)` (`Đ` = `C490`).
- **DevTools restarts the running app when a source file is recompiled** (`spring-boot-devtools` is on
  the classpath; the IDE auto-builds on save). Each restart fires `ApplicationReadyEvent`, so the nightly
  job's catch-up runs AGAIN — on the real DB that is a write. Seen 2026-12-02 (P9-3 re-test): editing
  `BookingService` while the clone app ran restarted it twice and ran the catch-up twice; a "Chạy ngay"
  sent meanwhile was skipped by the job's no-overlap guard. **Stop the app before editing code**, then
  restart it on purpose. The same holds for **the owner's app**: an app started from VS Code reads the
  main tree's `target/classes`, so a `./mvnw` build there (or a `.java` edit VS Code compiles) restarts
  it — and with the job on, that is a catch-up on the real DB. Check `netstat` for `:8080` first; if it
  is running, build, test and drive the clone from a worktree in the scratchpad (its own `target/`), and
  copy the files into the main tree once at the end (P9-5, 2026-12-03). **Seen again 2026-12-18 (#29 fix):**
  editing `TripRepository.java` in the main tree while the owner's app ran restarted it within seconds,
  and its catch-up booked 30 simulated customers on the real DB. Editing docs is safe — they are not on
  the classpath; editing `src/` is not.
- **VS Code's Java compiler can hide a javac error from `mvnw`.** The IDE (ECJ) recompiles on save into
  the same `target/classes`, and on a compile error it still writes a `.class` whose broken method throws
  `java.lang.Error: Unresolved compilation problem` when called. That file is newer than the source, so
  `./mvnw compile` answers "Nothing to compile" and `mvnw test` passes unless a test calls that method. Found
  2026-12-18 (#37 fix): a duplicate local variable in `showEditTripForm` surfaced only as a 500 on the edit
  form. Before believing a build, run `./mvnw -o clean test-compile` (or `clean test`), or
  `grep -a -c "Unresolved compilation" target/classes/.../X.class`.
- **Console log is mojibake** under Git Bash (Vietnamese output) — this is the
  Windows console charset, not the app, and it was identical under the old
  `System.out`. Judge from the HTTP response and the DB, not the console text.

## Referential integrity is service-level, not DB-level

The JDBC URL sets `sessionVariables=foreign_key_checks=0`, so **MySQL will not
reject an orphan**. Any guard protecting a FK lives in a Service and must be
proven by driving it. After a delete-path change, check for orphans explicitly:

```bash
"$MYSQL" -uroot -pgiangmysql -e "
SELECT i.id,'ORPHAN bus' FROM busmanagement.incidents i
  LEFT JOIN busmanagement.buses b ON b.id=i.bus_id WHERE b.id IS NULL
UNION ALL SELECT i.id,'ORPHAN driver' FROM busmanagement.incidents i
  LEFT JOIN busmanagement.drivers d ON d.user_id=i.driver_id
  WHERE i.driver_id IS NOT NULL AND d.user_id IS NULL;" 2>/dev/null
```

## Flows worth driving

- **Delete guards** — bus/driver with trips or incidents must be blocked; clearing
  the blocker must then let the delete through (a guard that is a dead end is a bug).
- **Trip FSM** — `updateTripStatus()` side effects: `ACTIVE→DEPARTED` sets bus
  `TRAVELING`; `DEPARTED→COMPLETED` sets `READY` **and adds route distance to the
  odometer**. Verify the odometer in the DB, not just the badge.
- **Incident `resolvedAt`** — stamped entering `RESOLVED`, cleared leaving it;
  `reported_at` must survive edits (`updatable = false`).
- **Soft-deleted trips** — `Trip` has `@SQLRestriction("is_deleted = false")`, so a
  soft-deleted trip vanishes from every query, including `JOIN FETCH`. Expect
  degradation (an incident showing "Ngoài hành trình"), not a crash.
