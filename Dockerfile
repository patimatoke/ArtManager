# Build only the Spring Boot API module (and its Maven parent).
FROM maven:3.9.9-eclipse-temurin-21 AS build
WORKDIR /workspace
COPY pom.xml .
COPY server/pom.xml server/pom.xml
RUN mvn -B -f server/pom.xml -N validate
COPY server/src server/src
RUN mvn -B -f server/pom.xml package -DskipTests

FROM eclipse-temurin:21-jre
WORKDIR /app
RUN useradd --system --uid 10001 appuser && mkdir -p /data/uploads && chown -R appuser:appuser /app /data
COPY --from=build /workspace/server/target/server-0.1.0.jar /app/app.jar
USER appuser
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=70.0 -XX:+UseSerialGC -Dfile.encoding=UTF-8"
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
