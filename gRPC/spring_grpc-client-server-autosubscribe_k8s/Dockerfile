# Stage 1: Build both modules using Maven and Java 27
FROM maven:3-eclipse-temurin-27 AS builder
WORKDIR /workspace

# Copy parent and module POMs first to cache Maven dependencies
COPY pom.xml .
COPY server/pom.xml server/
COPY client/pom.xml client/
RUN mvn dependency:go-offline -B

# Copy source code and .proto files, then package the JARs
COPY server/src server/src
COPY client/src client/src
RUN mvn clean package -DskipTests -B

# Stage 2: Lightweight runtime image
FROM eclipse-temurin:27-jre
ARG MODULE
WORKDIR /app

# Copy the built Spring Boot fat JAR for the target module (server or client)
COPY --from=builder /workspace/${MODULE}/target/${MODULE}-*.jar app.jar

# Set short DNS cache TTL so Kubernetes pod restarts re-resolve immediately
ENV JAVA_TOOL_OPTIONS="-Dnetworkaddress.cache.ttl=5"

EXPOSE 9090
ENTRYPOINT ["java", "-jar", "app.jar"]
