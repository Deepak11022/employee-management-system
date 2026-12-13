# ---------- Build stage ----------
FROM maven:3.9.9-eclipse-temurin-21 AS build
WORKDIR /app
COPY pom.xml .
RUN mvn -q -Pgemini dependency:go-offline || true
COPY src ./src
# Build WITH the Gemini integration (Spring AI Google GenAI); no API key is needed or embedded at build time.
RUN mvn -q -Pgemini -DskipTests package

# ---------- Runtime stage ----------
FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
RUN addgroup -S ems && adduser -S ems -G ems
COPY --from=build /app/target/employee-management-system-1.0.0.jar app.jar
USER ems
EXPOSE 8080
HEALTHCHECK --interval=30s --timeout=5s --start-period=60s --retries=5 \
    CMD wget -qO- http://localhost:8080/actuator/health | grep '"status":"UP"' || exit 1
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75.0", "-jar", "app.jar"]
