# Project Guidelines

Apply these rules to every file generated or modified in this project.

## Code style
- Root Java package: `com.example.fitnessclub`. Subpackages: `domain`, `domain.enumerate`, `repository`, `service`, `web` (with `web.dto`, `web.mapper`, `web.error`), `config`, `exception`.
- Do not use `final` on classes, methods, parameters, or local variables. `final` is required only on constants (`static final`) and on dependency fields injected via Lombok `@RequiredArgsConstructor`.
- Constants use UPPER_SNAKE_CASE. Classes UpperCamelCase, methods/fields lowerCamelCase. Fields are private.
- All comments and Javadoc in English, concise, explaining business rules where needed.
- No magic strings or numbers: error messages, titles, limits, and default values are `static final` constants (messages in `ApiMessages` / `DomainMessages` / `ServiceMessages` in the `exception` package).
- Keep code minimal: no dead or unused declarations.
- Use Lombok only for `@RequiredArgsConstructor`, `@Slf4j` and `@UtilityClass` (constant/helper classes).
- JPA entities contain data only. They have: JPA annotations, private fields, a `protected` no-argument constructor, public constructors that only assign fields (no validation, no logic), and hand-written getters. Entities must have NO setters of any kind and no mutator-like methods (no setX, withX, markX, updateX, changeX, cancel, complete, etc.). Never use Lombok on entities (`@Getter`, `@Setter`, `@Data`, `@NoArgsConstructor`, `@AllArgsConstructor`, `@Builder` are forbidden).

## Stack
- Java 25, Maven, Spring Boot 4.1.2 (do not upgrade), PostgreSQL 18, Flyway, Lombok, JUnit 5, Mockito, AssertJ, Awaitility, Testcontainers. H2 is forbidden.
- Boot 4 specifics: use `spring-boot-starter-webmvc`, `spring-boot-starter-validation`, `spring-boot-starter-flyway`; Jackson 3 types live in `tools.jackson.*` (annotations stay in `com.fasterxml.jackson.annotation`); test slices/auto-configs moved to new Boot 4 modules and packages (e.g. `@DataJpaTest`, `@AutoConfigureTestDatabase`, `@AutoConfigureRestTestClient`).
- NEVER guess imports. If something does not compile, check the Spring Boot 4.1 docs / migration guide or inspect the jar contents.

## Architecture: ANEMIC domain model
- Layers: domain -> repository -> service -> web. Controllers use only services, record DTOs and mappers; never repositories or JPA entities.
- JPA entities (domain) contain ONLY data: fields and JPA mapping. No Lombok accessors or constructors, business methods, validation logic, or state transitions inside entities.
- ALL business rules, invariants and state transitions live in services (`@Service`, `@Transactional`, Clock injected for time).
- State is changed only inside service action methods by building a new instance of the entity with the same id and version through the full constructor and persisting it with repository.save(...) (merge). Always continue with the instance returned by save(). Optimistic locking is preserved because the copy carries the loaded version.
- Status is changed only inside dedicated action methods of services (e.g. `complete`, `cancel`). Never call `setStatus` from controllers, mappers, tests of other layers or any generic update method.
- DTOs are records. Mapping entity<->DTO only in `@Component` mappers.
- Two validation levels: Bean Validation on request DTOs + business checks in services.
- `@Version` on entities that have state. Schema only via Flyway migrations (`ddl-auto: validate`).
- Do not add generic status-change endpoints (no PUT/PATCH of status). Transitions are `POST /api/<resource>/{id}/<action>`.
- Errors: `@RestControllerAdvice` + `ProblemDetail`. 400 validation (list of fields), 404 not found, 409 business-rule violation / forbidden transition / uniqueness / optimistic lock, 429 not used. No stack traces or SQL in responses.
- Define API path constants inside each controller.

## Tests
- Unit tests: `*Test`, no Spring context, no Docker, Mockito for services (Surefire, `mvn test`).
- Integration tests: `*IT` in package `integration`, PostgreSQL via Testcontainers with `@ServiceConnection`, same Flyway migrations (Failsafe, profile `integration`).
- E2E tests: `*E2EIT` in package `e2e`, `@SpringBootTest(webEnvironment = RANDOM_PORT)` + `RestTestClient`, only through HTTP, no injected beans/repositories, no `@Transactional`.
- Tests must be independent of execution order (unique data per test, cleanup script for integration tests).
- Tests create entities through constructors (including the full constructor with id and version); do not use reflection to set fields.
- Run `mvn -q clean verify` after each task and fix everything before finishing.

## Process
- Follow `docs/SPEC.md` exactly. Do not invent extra business rules or endpoints; if the spec is ambiguous, pick the simplest interpretation and list it under "Assumptions" in README.
