FROM eclipse-temurin:25-jdk-alpine AS build
WORKDIR /build
COPY .mvn .mvn
COPY mvnw pom.xml ./
RUN sed -i 's/\r$//' mvnw && chmod +x mvnw
COPY src/main src/main
# CI runs verify against Testcontainers. The image build needs no Docker socket.
RUN --mount=type=cache,target=/root/.m2 ./mvnw -B -Dmaven.test.skip=true package

FROM eclipse-temurin:25-jre-alpine
WORKDIR /app
COPY --from=build /build/target/*.jar backend.jar
RUN mkdir /app/keys && chown 10001:10001 /app/keys && chmod 700 /app/keys
USER 10001:10001
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "backend.jar"]
