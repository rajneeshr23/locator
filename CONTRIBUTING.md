# Contributing to Locator

Thank you for contributing to **Locator**, an AI-powered last-mile navigation platform.

## Source of Truth & Guardrails

Before making changes, review:
- [README.md](README.md) — Locked architectural decisions and repository structure.
- [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) — System architecture, data models, API/event contracts, and phased roadmap.
- [.cursorrules](.cursorrules) — Engineering and architectural guardrails.

## Core Engineering Rules

1. **Incremental Phases:** Implement only the current phase's scope. Do not scaffold unrequested future microservices or stubbed placeholder services.
2. **Build System:** Use **Gradle Kotlin DSL (`build.gradle.kts`)** and centralized versions in `gradle/libs.versions.toml` for all Java 21 Spring Boot services and the Kotlin Android app. Do not introduce Maven `pom.xml` files.
3. **Database Isolation:** Each service owns its PostgreSQL database exclusively. Never write cross-service SQL queries or access another service's tables. Use versioned Flyway migrations (`V{n}__{description}.sql`).
4. **AI & Provider Replaceability:** Never hard-code a single Vision AI, Translation AI, or Navigation SDK provider. Program against provider interfaces and maintain working local `MockProvider` adapters.
5. **Security & Privacy:** Never commit `.env`, API keys, JWT private keys, or database passwords. Update `.env.example` whenever a new configuration variable is introduced.
6. **Definition of Done:** Every change must include real runnable code, input validation, migrations (where applicable), and automated tests that pass locally before opening a PR.

## Local Workflow

1. Copy `.env.example` to `.env`.
2. Start local infrastructure: `docker compose up -d`.
3. Verify container health: `docker compose ps` or `./scripts/dev/verify-infra.ps1`.
4. Run Gradle checks: `./gradlew check` (or `.\gradlew.bat check` on Windows).

## Commit & Branch Conventions

- Branch naming: `feat/<phase>-<short-description>`, `fix/<short-description>`, `docs/<short-description>`.
- Keep commits scoped to a single logical change or phase step.
