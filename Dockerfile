# ── Stage 1: Build Fat JAR with Maven & Java 21 ─────────────────────
FROM maven:3.9.6-eclipse-temurin-21-alpine AS build
WORKDIR /app

# Cache Maven dependencies layer
COPY pom.xml .
RUN mvn dependency:go-offline -B

# Copy sources and specifications
COPY src ./src
COPY specs ./specs

# Package executable fat JAR with all dependencies bundled
RUN mvn clean package -DskipTests

# ── Stage 2: Lightweight Java 21 JRE Runtime ───────────────────────
FROM eclipse-temurin:21-jre-alpine
WORKDIR /app

# Copy built fat JAR from build stage
COPY --from=build /app/target/sap-bill-crawler-*-jar-with-dependencies.jar /app/app.jar

# Copy frontend assets (HTML, CSS, JS served by BillServer)
COPY frontend ./frontend

# Create local data directory for fallback embedded H2 storage
RUN mkdir -p /app/data

# Default port (Render automatically overrides this via $PORT)
ENV PORT=8080
EXPOSE 8080

# Launch server
ENTRYPOINT ["sh", "-c", "java -jar app.jar"]
