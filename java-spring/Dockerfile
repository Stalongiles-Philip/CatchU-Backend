# Builds and runs the CatchU server. Used by Render, and works with any Docker host.
# Build from the repository root, because the demo data lives in ../contract:
#   docker build -f java-spring/Dockerfile -t catchu-backend .

FROM eclipse-temurin:21-jdk AS build
WORKDIR /src
COPY contract ./contract
COPY java-spring/gradlew java-spring/settings.gradle.kts java-spring/build.gradle.kts ./java-spring/
COPY java-spring/gradle ./java-spring/gradle
WORKDIR /src/java-spring
# Download dependencies first so this layer is cached between builds.
RUN ./gradlew --no-daemon dependencies > /dev/null
COPY java-spring/src ./src
RUN ./gradlew --no-daemon bootJar -x test && cp build/libs/*.jar /app.jar

FROM eclipse-temurin:21-jre
RUN useradd --system --uid 10001 catchu
USER catchu
COPY --from=build /app.jar /app.jar
# Sized for small instances (512 MB on Render's free and starter plans).
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=70 -XX:+UseSerialGC -Xss512k -XX:TieredStopAtLevel=1"
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app.jar"]
