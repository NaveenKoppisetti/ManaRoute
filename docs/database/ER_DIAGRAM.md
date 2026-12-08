# ERD — approved core and deferred entities

~~~mermaid
erDiagram
 USERS ||--o| DRIVER_PROFILES : has
 DRIVER_PROFILES ||--o{ VEHICLES : owns
 DRIVER_PROFILES ||--o{ TRIPS : drives
 VEHICLES ||--o{ TRIPS : operates
 LOCATIONS ||--o{ ROUTE_STOPS : represents
 ROUTES ||--|{ ROUTE_STOPS : contains
 ROUTES ||--o{ TRIPS : defines
 ROUTES ||--o{ REFERENCE_FARES : benchmarks
 TRIPS ||--|{ TRIP_SEGMENTS : contains
 TRIPS ||--o{ TRIP_EVENTS : records
 TRIPS ||--o{ TRIP_FARES : prices
 TRIPS ||--o{ BOOKINGS : receives
 TRIP_FARES ||--o{ FARE_QUOTES : prices
 TRIP_FARES ||--o{ BOOKINGS : snapshots
 REFERENCE_FARES o|--o{ FARE_QUOTES : benchmarks
 USERS ||--o{ FARE_QUOTES : receives
 USERS o|--o{ BOOKINGS : reserves
 FARE_QUOTES o|--o| BOOKINGS : confirms
 USERS ||--o{ TRAVEL_REQUESTS : submits
 TRAVEL_REQUESTS ||--o{ TRIP_PROPOSALS : receives
 TRIPS ||--o{ TRIP_PROPOSALS : offers
 FARE_QUOTES ||--o| TRIP_PROPOSALS : prices
 TRAVEL_REQUESTS o|--o{ BOOKINGS : generates
 BOOKINGS ||--o{ REPORTS : concerns
 USERS ||--o{ IDEMPOTENCY_RECORDS : submits
 USERS o|--o{ AUDIT_LOGS : acts
 TRIPS ||--o| VEHICLE_LOCATIONS : tracks_P1
 ROUTES ||--o{ BUS_SCHEDULES : supports_P1
 BUS_SCHEDULES ||--o{ BUS_SCHEDULE_STOPS : contains_P1
 ROUTE_STOPS ||--o{ BUS_SCHEDULE_STOPS : identifies_P1
~~~

This conceptual view shows the principal links. The [dictionary](DATA_DICTIONARY.md) and [integrity specification](DATABASE_DESIGN.md) define exact bindings. A travel request may have at most one active booking. Sibling proposals do not hold seats. Candidate groups are derived under PD-05. The permanent route-family lock anchor is the routes row with version 1. P1 entities are deferred.
