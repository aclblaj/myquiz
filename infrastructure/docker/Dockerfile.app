# Multi-stage Dockerfile for myquiz-app (Spring Boot Web App)

# Build stage
FROM maven:3.9.11-amazoncorretto-25 AS builder
ENV MVN_HOME=/usr/share/maven
WORKDIR /build
COPY . .
# Build the application together with its reactor dependencies, including the shared contracts.
RUN mvn -pl myquiz-app -am clean package -DskipTests

# Runtime stage
FROM amazoncorretto:25-alpine3.24
WORKDIR /app
RUN apk add --no-cache curl
COPY --from=builder /build/myquiz-app/target/myquiz-app-*.war /app.war
ENTRYPOINT ["java","-jar","/app.war"]
EXPOSE 8082
