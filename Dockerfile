# Stage 1: build the jar with the full JDK and Maven.
FROM eclipse-temurin:17-jdk AS build
WORKDIR /build
COPY mvnw pom.xml ./
COPY .mvn .mvn
# Dependencies get their own layer, so a code change does not download them again.
RUN sh mvnw -B -q dependency:go-offline
COPY src src
# Tests already ran in the CI build-test job.
RUN sh mvnw -B -q package -DskipTests

# Stage 2: only the JRE and the jar, run as an unprivileged user.
FROM eclipse-temurin:17-jre
RUN useradd --system --uid 10001 intermond
WORKDIR /app
COPY --from=build /build/target/intermond-*.jar app.jar
USER 10001
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
