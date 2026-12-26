# Bus Management System

[![Java](https://img.shields.io/badge/Java-17-orange?logo=openjdk)](https://openjdk.org/)
[![Spring Boot](https://img.shields.io/badge/Spring%20Boot-4.0.8-brightgreen?logo=springboot)](https://spring.io/projects/spring-boot)
[![MySQL](https://img.shields.io/badge/MySQL-8.x-blue?logo=mysql)](https://www.mysql.com/)
[![Maven](https://img.shields.io/badge/Maven-3.9%20(wrapper)-red?logo=apachemaven)](https://maven.apache.org/)
[![License](https://img.shields.io/badge/License-Academic%20Project-lightgrey)](#license)

Bus Management System is a Spring Boot application for running a coach company's operations — fleet, routes, drivers, trips and incidents — with a decision-support layer on top: a demand forecast, reinforcement recommendations with cost and profit, and a what-if simulation. Everything is used by an administrator; there is no customer or driver portal and no login (see Current Status).

Scheduling is **rule-based** and the demand forecast is **statistical**; nothing here is machine learning. The 10-second scanner, the nightly job and auto-assignment apply business rules, and the demand forecast is a calendar Poisson regression written in plain Java. The historical data the forecast learns from, and the nightly customers, are **simulated** (see `BusManagement/docs/architecture/setup_guide.md` §4.3).

---

## 🚀 Key Features

### Operations
*   **Fleet & vehicle management:** buses, bus types and seat capacity, odometer and maintenance thresholds, status (`READY` / `TRAVELING` / `REPAIRING`).
*   **Routes & stations:** ordered stop lists, distance, duration, a preferred bus type, and an optional holiday passenger flow used by the forecast.
*   **Drivers:** one form creates the user account and the driver profile. Enforced for every assignment: licence valid on the departure date, at most 8 driving hours a day, 30 minutes of rest between trips, and at least 2 rest days in each calendar month.
*   **No duplicates:** a second bus with the same plate, station with the same name, driver with the same licence number, or route with the same stops is refused.
*   **Trip scheduling & lifecycle:** manual trips with conflict checks, a trip state machine (`PENDING_APPROVAL → ACTIVE → DEPARTED → COMPLETED`, or `CANCELLED`) that keeps bus status in sync, soft delete. A trip can depart from 30 minutes before its departure time and be completed from 30 minutes before its expected arrival.
*   **Regular timetable** (`/admin/timetable`): 06:00, 12:00 and 18:00 trips for the three two-way route pairs, 45 days ahead. Buses and crews run in loops, and planned maintenance days and rest days are respected.
*   **Counter ticket sale** (`/admin/bookings/counter`): the clerk picks a slot, the system picks the trip. Two counters cannot oversell the last seats (pessimistic lock); a refused group is recorded as unmet demand.
*   **Extra-trip scanner:** every 10 seconds a background job flags departure slots sold above 90 % of their seats and prepares an extra trip, with one bus and one driver for the whole round trip, for the administrator to approve.
*   **Nightly job** (01:00, and once at startup): books simulated customers, closes the trips that have run, extends the timetable to 45 days, and proposes extra round trips from the forecast. The administrator still approves every extra trip.
*   **Dispatch board, incident log, dashboard & analytics.**

### Decision support
*   **Demand forecast** (`/admin/analytics/forecast`): passengers per route × departure hour for the next 45 days (90-day preview), holiday effects learned from data, and a self-check against a naive baseline.
*   **Reinforcement recommendation** (`/admin/analytics/recommendation`): one card per extra trip a busy slot needs, with a bus and driver reserved across cards, the expected passengers it would carry, revenue, cost and profit.
*   **What-if simulation** (`/admin/analytics/what-if`): add or remove buses and drivers, scale demand, override cost rates — and see how many needed extra trips the fleet can cover after the trips already scheduled.
*   **Route-pair plan** (`/admin/analytics/pair-plan`) and **slot outcomes** (`/admin/analytics/slot-outcomes`): extra round trips per pair and day; how full past slots were and how many customers were refused.
*   **Driver recommendation, vehicle replacement ranking, cost parameters.**

---

## 🛠️ Tech Stack

*   **Backend:** Java 17, Spring Boot 4.0.8 (Spring MVC, Spring Data JPA / Hibernate, Spring Scheduler, Spring Security on the classpath but permit-all by code), Lombok
*   **Database:** MySQL 8
*   **Frontend views:** Thymeleaf, Bootstrap 5, Chart.js
*   **Build:** Maven wrapper (`mvnw`, Maven 3.9.12)

---

## 📐 Architecture

The application follows a layered architecture:

```
[Browser]  — Thymeleaf pages, a little JavaScript / AJAX
     │ HTTP
     ▼
[Controller layer]  (MVC controllers + one REST controller)
     │
     ▼
[Service layer]     (business rules, trip FSM, validation, forecast, recommendation)
     │
     ▼
[Repository layer]  (Spring Data JPA)
     │
     ▼
[MySQL]
```

---

## 🗄️ Database

Tables: `users`, `drivers`, `bus_types`, `buses`, `stations`, `routes`, `route_stations`, `trips`, `trip_co_drivers`, `incidents`, `cost_parameters`, `bookings`, `bus_later_maintenance_dates`. Full reference: `BusManagement/docs/architecture/database_schema.md`.

---

## 📂 Project Structure

```
BusManagement/
├── src/
│   ├── main/
│   │   ├── java/giang/com/BusManagement/
│   │   │   ├── config/          # Security, demo seed (DataInitializer), history generator (HistoricalDataBackfill), simulated customers and operation
│   │   │   ├── controller/      # MVC controllers and one REST controller (admin/)
│   │   │   ├── domain/          # JPA entities, enums, small pure rules (location, rest days, timing), the holiday calendar
│   │   │   ├── dto/             # View models for the dashboard and decision-support pages
│   │   │   ├── repository/      # Spring Data JPA repositories
│   │   │   └── service/         # Business logic, trip FSM, timetable, booking, nightly job, forecast model, recommendation, what-if
│   │   └── resources/
│   │       ├── templates/       # Thymeleaf pages
│   │       └── application*.properties
│   └── test/                    # JUnit tests (separate test database) and the forecast reference fixtures
├── docs/
│   ├── ai/                      # Prompts and rules for AI assistants
│   ├── architecture/            # Setup guide, database schema, trip lifecycle
│   ├── development/             # Roadmap, functional spec, decision logs, demo script, proposal coverage
│   ├── reports/                 # Findings register of the project review
│   ├── study/                   # Study lessons for the thesis defence
│   ├── testing/                 # Test cases
│   └── todo/                    # Defect register
└── pom.xml
```

---

## 💻 Getting Started

Full instructions: `BusManagement/docs/architecture/setup_guide.md`.

1.  **Database:** run MySQL 8 and set the credentials in `BusManagement/src/main/resources/application.properties` (default URL `jdbc:mysql://localhost:3306/busmanagement`; the host can be overridden with `MYSQL_HOST`).
2.  **Run:**
    ```bash
    cd BusManagement
    ./mvnw spring-boot:run                                          # default: keeps the data
    ./mvnw spring-boot:run -Dspring-boot.run.profiles=demo          # WIPES the database and seeds sample data
    ./mvnw spring-boot:run -Dspring-boot.run.profiles=backfill      # adds the simulated trip history the forecast needs
    ```
    *(On Windows, use `.\mvnw.cmd`.)* Never run `demo` on a database whose history you want to keep.

    **Starting the app writes to the database:** the nightly job runs once at startup. To only look around, add `-Dspring-boot.run.jvmArguments="-Ddispatch.nightly.enabled=false"`.

    **First run on an empty database:** run `demo` once and stop it, then run `backfill`. The sample data numbers its routes differently from the author's database, so give the six route ids on this run and on every later start: `-Dspring-boot.run.jvmArguments="-Dbackfill.route-ids=2,9,5,10,7,8"`. Without them `backfill` stops with a message and writes nothing. Details: setup guide §4.3.
3.  **Open:** `http://localhost:8080/admin/dashboard`.
4.  **Tests:** `./mvnw test` — uses its own database `busmanagement_test`, never the real one. On 2026-12-26: 529 tests, 0 failures, 1 skipped.
5.  **Demo:** follow `BusManagement/docs/development/booking_demo_script.md` (in Vietnamese, about 10 minutes, back up first).

---

## 📊 Current Status

*   **Done (roadmap Phases 0–9):** operations modules, business-rule validation, incident management, driver recommendation, simulated history, demand forecast, reinforcement recommendation with cost and profit, vehicle replacement ranking, what-if simulation, and booking as demand input (counter sale and simulated customers).
*   **Not built:** customer portal (search, online booking, seat choice, payment, ticket cancellation, reviews), driver portal (own schedule, QR check-in, driving log), login and roles, email/SMS, a screen for bus types, fare management, revenue charts by day/month/year. Most were left out by decision — see `BusManagement/docs/development/THESIS_ROADMAP.md` §4.
*   **Item by item against the two proposals:** `BusManagement/docs/development/proposal_coverage.md` (in Vietnamese).

---

## 👤 Author
Developed by **Giang**  
Thesis Project — International University  
*A Web-Based Bus Operations Management and Decision Support System with Rule-Based Scheduling and Statistical Demand Forecasting*  
