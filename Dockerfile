FROM eclipse-temurin:17-jdk-jammy AS build
WORKDIR /workspace
COPY gradlew build.gradle.kts settings.gradle.kts ./
COPY gradle ./gradle
COPY src ./src
RUN sh gradlew --no-daemon -Dorg.gradle.workers.max=2 \
    -Pkotlin.compiler.execution.strategy=in-process bootJar

FROM eclipse-temurin:17-jre-jammy
WORKDIR /app
RUN groupadd --gid 10001 escuela && useradd --uid 10001 --gid escuela --no-create-home escuela
COPY --from=build --chown=escuela:escuela /workspace/build/libs/*-SNAPSHOT.jar /app/deportes-api.jar
ENV JAVA_TOOL_OPTIONS="-Xms64m -Xmx192m -Xss512k -XX:ReservedCodeCacheSize=48m -XX:MaxDirectMemorySize=32m -XX:+ExitOnOutOfMemoryError"
USER escuela
EXPOSE 10000
ENTRYPOINT ["java", "-jar", "/app/deportes-api.jar"]
