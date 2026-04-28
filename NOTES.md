# CP Coach — Developer Notes

## BCrypt strength and integration tests

`SecurityConfig` sets BCrypt strength 12, which is correct for production
(~300 ms per hash on modern hardware). If integration tests register multiple
users, this will make the test suite slow.

When integration tests are added, introduce a `test` Spring profile with a
`BCryptPasswordEncoder` bean at strength 4:

```java
@Configuration
@Profile("test")
public class TestSecurityConfig {
    @Bean
    @Primary
    public BCryptPasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(4);
    }
}
```

Activate with `@ActiveProfiles("test")` on the test class.

---

## Database migrations

`spring.jpa.hibernate.ddl-auto: update` is used in development for fast
iteration. Before any production deployment, replace this with a proper
migration tool such as Flyway or Liquibase.

The nullable `user_id` columns added to `hints` and `submissions` in
Weekend 3 Stage 4 were applied via `ddl-auto: update`. In production these
would need explicit `ALTER TABLE` migrations with rollback scripts.

---

## JWT_SECRET

Must be set as an environment variable before starting the app:

```powershell
$env:JWT_SECRET = "your-secret-at-least-32-bytes-long"
$env:ANTHROPIC_API_KEY = "sk-ant-..."
mvn spring-boot:run
```

The app fails fast at startup if the secret is missing or shorter than
32 bytes. Never commit the secret — `.env` files are in `.gitignore`.
