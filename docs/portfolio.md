# Presenting Linkloom

**Linkloom · Full-stack URL shortener and analytics workspace**

Java 21, Spring Boot, Spring Security, React, PostgreSQL, Flyway, Docker

## Résumé bullets

- Built a full-stack URL shortener with custom aliases, expiry, pause and resume controls, and downloadable QR codes using React and Spring Boot.
- Implemented account-scoped link management with Spring Security sessions, BCrypt password hashing, and CSRF protection.
- Designed transactional click counters and UTC daily aggregates in PostgreSQL. Wrote integration tests for concurrent redirects, duplicate aliases, and ownership isolation.

## Interview walkthrough

**How do you prevent duplicate aliases?** The database primary key is the authority. Two users may ask for the same alias at the same time. One insert succeeds and the other gets a conflict. Generated aliases use seven random lowercase alphanumeric characters and retry if a collision occurs.

**What happens under concurrent traffic?** Each redirect locks the matching link row. It checks whether the link is eligible to redirect and updates both counters in one transaction. That also prevents two first-of-day requests from creating the same daily bucket. The trade-off is serialization on a popular URL. At higher traffic, an event queue and asynchronous aggregation could move counting off the redirect path at the cost of eventual consistency and additional delivery handling.

**Why use 302 and no-store?** A short link can expire or be paused. A temporary response with caching disabled asks clients to resolve the link on each new request, so changes can take effect and counted requests reach the service.

**Why keep daily aggregates?** The dashboard queries a small set of UTC buckets for each reporting window and the database avoids storing one row per visit. This design gives up visitor-level analysis. Counts include repeated visits and automated GET requests.

**What proves the behavior?** The integration tests exercise the real API and database. One test fires 12 concurrent public requests against a link with no existing daily bucket and checks both stored counters. Run the tests from the README and step through the redirect transaction before discussing it in an interview.
