# VoltCycle

VoltCycle is a battery waste collection and recycling management app built with Java 17+, Spring Boot 3, Spring Security, Spring Data JPA, MySQL, and a vanilla HTML/CSS/JavaScript interface.

## Run locally

1. Install Java 17 or newer and MySQL 8.
2. Create a database/user, or use the default local MySQL connection in `application.properties` (`root` with an empty password).
3. Run `mvnw.cmd clean verify`, then `mvnw.cmd spring-boot:run`.
4. Open `http://localhost:8080`. Hibernate creates/updates tables and the startup seeder creates demo accounts, five collection centers, and eight sample submissions.

Configure database settings with `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`, and `SPRING_DATASOURCE_PASSWORD`; the legacy `DB_URL`, `DB_USERNAME`, and `DB_PASSWORD` aliases are also supported. Local defaults connect to `voltcycle` on localhost with the MySQL `root` account and an empty password. Uploads are stored in `uploads/` by default; set `UPLOAD_DIR` to change this. The public scanner starts as soon as a photo is selected and fills in the submission estimate and matching facilities. Set `GEMINI_API_KEY` to enable Gemini Vision analysis (primary model with automatic fallback); without a key, the scanner uses the logged rule-based fallback.

[![Live Demo](https://img.shields.io/badge/Live_Demo-voltcycle.duckdns.org-84cc16?style=for-the-badge)](https://voltcycle.duckdns.org)


## Demo sign-in

- Admin: `admin@voltcycle.local` / `AdminDemo123!`
- Collector: `maya@voltcycle.local` or `liam@voltcycle.local` / `Collector123!`

These are local demonstration credentials. Replace them before any non-demo deployment.

## Main routes

- Public experience: `/` and `/index.html`
- Sign-in: `/login.html`
- Admin operations: `/admin.html`, `/api/admin/**`
- Collector route: `/collector.html`, `/api/collector/**`
- Public API: `/api/public/centers`, `/api/public/categorize`, `/api/public/submissions`

The application uses cookie-backed sessions and CSRF protection (`XSRF-TOKEN` cookie and `X-XSRF-TOKEN` header). The browser client obtains the token from `/api/auth/csrf`.

Material recovery values and safety guidance are estimates for routing and education; they are not a substitute for facility safety procedures or laboratory analysis.
