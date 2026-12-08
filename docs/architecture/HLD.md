# High-level design V1.0
Modular monolith; one Angular mobile-first app, one Spring Boot REST service, one PostgreSQL database. No internal HTTP calls between modules. Package by feature, constructor injection, controllers → services → domain logic/repositories. DTOs only across API boundary.
```mermaid
flowchart TD
 P[Passenger] --> UI[Angular]
 D[Driver] --> UI
 A[Admin] --> UI
 UI -->|HTTPS JSON| S[Spring Security JWT]
 S --> C[REST controllers]
 C --> M[Business modules]
 M --> J[JPA repositories]
 J --> DB[(PostgreSQL)]
 UI -.-> MAP[Map tiles optional]
```
Modules: auth, user, driver, vehicle, location, route, trip, discovery, booking, demand, fare, tracking, bus, admin, analytics, security, config, common. Discovery reads route/trip/capacity/fare; booking coordinates trip/capacity/fare; demand uses route and trip then booking; tracking verifies trip; admin calls domain services; analytics read-only. Booking never calls demand. Demand acceptance and trip exceptions use shared booking logic within one command transaction. Discovery reads only. See the [transaction and lock matrix](TRANSACTION_AND_LOCK_MATRIX.md). Frontend standalone components, lazy role routes, Reactive Forms, HttpClient, interceptors, guards, Signals/RxJS; no NgRx initially. Leaflet P1; map provider policy must be verified.
```mermaid
flowchart LR
 Browser --> Static[Render static site]
 Browser -->|HTTPS REST| Backend[Render Docker service]
 Backend -->|TLS JDBC| DB[(Neon PostgreSQL)]
 GitHub --> CI[GitHub Actions]
 CI --> Backend
```
Hosting is proposed, not provisioned. See deployment and security documents.

The approved P0 baseline sets the committed trip as the booking consistency boundary. Directional OD fares are independent of capacity counters. The trip serializes both segmented reservations and stop actions, checking recorded onboard occupancy at boarding. Demand groups are advisory. Driver commitment creates a confirmed trip before passengers receive actionable offers. See the [decision index](../decisions/ARCHITECTURE_DECISIONS.md) and [state machines](DOMAIN_STATE_MACHINES.md).
