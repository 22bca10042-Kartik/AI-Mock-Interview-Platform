FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app
COPY pom.xml .
COPY src ./src
RUN mvn -q -DskipTests package

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /app/target/*.jar app.jar
ENV SPRING_PROFILES_ACTIVE=prod
EXPOSE 8080
# Render free tier has 512 MB RAM — keep JVM heap small
# Free tier gives 0.1 CPU: skip the C2 compiler and use the single-threaded
# collector so startup spends its cycles on the app instead of on JIT and GC.
ENTRYPOINT ["java", "-Xmx384m", "-Xms256m", "-XX:+UseSerialGC", "-XX:TieredStopAtLevel=1", "-jar", "app.jar"]
