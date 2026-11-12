# Project context

- Personal-finance application for recording dated account-balance snapshots.
- Project brief in `docs/project-brief.md`
- Database schema policy in `docs/db-schema-policies.md`
- Feature contracts and plans in `docs/features/`

## Technology stack

- Scala 3 / Java 21 application using Play, Twirl, Guice, doobie, and Cats Effect.
- Read build.sbt and project build/plugin files for exact dependency versions.
- Read the Docker Compose configuration for the PostgreSQL image and port mappings.
- Play forms handle validation; authenticated actions and standard CSRF handling protect forms.
- Explicit SQL persistence.
- Session-based authentication; jBCrypt for password hashing.
- Plain CSS assets under `public/`.

## Implementation rules
- Prefer simple, explicit, testable designs over abstraction-heavy solutions.
- Prefer explicit SQL-oriented persistence and transactions.
- Do not introduce an ORM or additional persistence framework unless explicitly requested.
- Change schema, routes, authentication behaviour, dependencies, or public workflows only within the explicitly approved scope. If a new need emerges, explain it and obtain approval before expanding the work.
- Preserve existing naming and error-handling conventions where possible.
- Keep changes within the approved scope; propose broader refactors separately.
- Keep validation explicit.
- Think carefully about transactional boundaries and historical integrity.
- Prefer incremental changes that keep diffs reviewable.

## Code organisation

- `app/controllers/`: HTTP actions; `app/forms/`: request validation.
- `app/services/`: application operations and repository delegation.
- `app/persistence/`: SQL repositories returning `ConnectionIO`.
- `app/models/`: domain types; `app/views/`: Twirl templates.
- Services currently execute repository operations synchronously through `.execute`.
- `conf/routes`: routes; `conf/application*.conf`: environment configuration.
- `conf/db/migration/default/`: versioned SQL migrations, applied using Flyway CLI.

## Development and verification

- `sbt run`: run the application; default URL is `http://localhost:9000`.
- `scripts/dev-start.sh` also starts database setup and applies migrations.
- Development PostgreSQL uses port **5432**; test PostgreSQL uses **5433**.
- Tests use `conf/application-test.conf`, ScalaTest+Play **7.0.2**, and Mockito helpers.
- Run targeted checks with `sbt 'testOnly <fully.qualified.Spec>'`.
- Run all tests with `sbt test`; coverage with `sbt coverage test coverageReport`.
- Database specs truncate test tables; never point them at development or production data.
- Scalafmt and Scalafix are configured; preserve existing Scala 3 conventions.
- Do not automatically start databases or apply migrations without permission.
- Distinguish proposed checks from executed checks. Report the commands actually run, their outcomes, and any blocked or unverified behaviour.
- Passing checks are evidence, not proof that the full contract is satisfied.


## Domain references

- General ownership, uniqueness and lifecycle rules: `docs/db-schema-policies.md`.
- Preserve user ownership boundaries and historical records.
- Treat documented requirements separately from verified implementation or database enforcement.

## Feature workflow and document authority

- For feature work, separate contract preparation, implementation planning,
  and implementation.
- Treat existing documents and code as inputs to investigation. Surface relevant
  ambiguities, contradictions, and potentially outdated claims rather than
  silently adopting them as requirements.
- Ask one clarification question at a time when an unresolved decision blocks
  progress or could change intended behaviour or scope.
- Obtain explicit approval of the feature contract before preparing the
  implementation plan, and approval of the plan before implementation.
- During planning, treat the approved contract as an input, not an editable
  draft. Propose necessary amendments for approval.
- Saving a contract or plan does not constitute approval.

