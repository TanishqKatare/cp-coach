# CP Coach

A learning tool for competitive programmers. When stuck on a Codeforces problem,
CP Coach gives you **progressive hints** — a gentle nudge first, then the algorithmic
approach if you're still stuck, then pseudocode-level guidance as a last resort.

The goal is to keep you in the productive struggle zone instead of either flailing
or cheating yourself out of growth by reading the editorial too early.

## Stack

- Java 21 (Eclipse Temurin LTS)
- Spring Boot 3.3
- PostgreSQL 16
- Anthropic Claude API (claude-sonnet-4-6)

## Running locally

### Prerequisites

- JDK 21, Maven 3.9+, Docker Desktop

### 1. Start PostgreSQL

```bash
docker compose up -d
```

### 2. Set your Anthropic API key (current shell only)

```powershell
$env:ANTHROPIC_API_KEY = "sk-ant-..."
```

### 3. Run the app

```bash
mvn spring-boot:run
```

### 4. Open Swagger UI

http://localhost:8080/swagger-ui.html

## API

| Method | Path | Description |
|--------|------|-------------|
| GET | `/api/v1/hints` | Get a hint for a problem |

Query params: `contestId`, `problemIndex`, `level` (1=NUDGE, 2=APPROACH, 3=NEAR_SOLUTION)

Example:
```
GET /api/v1/hints?contestId=1850&problemIndex=A&level=1
```
