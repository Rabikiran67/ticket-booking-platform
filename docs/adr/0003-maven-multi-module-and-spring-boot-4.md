# ADR 0003: Maven multi-module build on Spring Boot 4.1 and Java 21

## Status

Accepted

## Date

2026-12-10

## Context

The platform will contain several Spring Boot services. Today only `user-service` exists. Each service must be buildable on its own, and a new machine must be able to build the repo without a separately installed Maven.

Java 21 is the current long-term support release. Spring Boot 4.1 is the current 4.1 line. start.spring.io lists the latest stable 4.1 patch as 4.1.3 (shown there as `4.1.3.RELEASE`). Maven Central publishes that release as version `4.1.3`.

Spring Boot 4 splits starters by technology. The servlet stack is `spring-boot-starter-webmvc`. Flyway is `spring-boot-starter-flyway` plus `flyway-database-postgresql`. Test support is a `-test` starter per technology, and `spring-boot-starter-test` still brings JUnit, AssertJ, and Mockito.

## Decision

The repository root is a Maven parent POM, `com.ticketbooking:ticket-booking-platform`, packaging `pom`. Its parent is `spring-boot-starter-parent` `4.1.3`. Java source and target are 21 through the `java.version` property.

`<modules>` lists `services/user-service` only. Later services are added as modules when they are created.

The Maven Wrapper (`mvnw`, `mvnw.cmd`, `.mvn/wrapper/maven-wrapper.properties`) is committed. The wrapper version is 3.3.4 and it downloads Maven 3.10.2 on first use. Nobody has to install Maven first.

## Consequences

- One command at the root, `mvnw clean verify`, builds every module that exists.
- `mvnw -pl services/user-service spring-boot:run` starts one service without building empty folders.
- Dependency versions come from the Spring Boot BOM. Service POMs do not pin Spring, Flyway, or Testcontainers versions.
- Adding a service means a new directory plus one `<module>` line. Forgetting the module line means the root build never sees that service.
- The first build downloads Maven and the dependencies. Later builds reuse the local cache.

## Alternatives considered

- **A separate POM per service and no parent.** Each service would repeat the Spring Boot version and the Java version. They would drift.
- **Install Maven globally and skip the wrapper.** The build would depend on whatever Maven version a laptop happens to have.
- **Spring Boot 3.** It is still supported, and the repository plan originally named it. Boot 4.1 is the current line on start.spring.io for this project, and its starter names are the ones we will keep using. Staying on 3 would mean a migration later for the same services.
- **Gradle.** A strong build tool. This project is a Java portfolio, and Maven is the build most Java services in companies still use. The team of one does not gain enough from a second build tool.
