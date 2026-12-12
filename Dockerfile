FROM maven:3.10.0-eclipse-temurin-27 AS build
WORKDIR /src
COPY mvnw .
COPY .mvn .mvn
COPY pom.xml .
COPY src src
RUN --mount=type=secret,id=maven-settings,required=false \
    --mount=type=secret,id=maven-truststore,required=false \
    if [ -f /run/secrets/maven-settings ] && [ -f /run/secrets/maven-truststore ]; then \
      MAVEN_OPTS="-Djavax.net.ssl.trustStore=/run/secrets/maven-truststore -Djavax.net.ssl.trustStorePassword=changeit" \
        mvn -s /run/secrets/maven-settings -B -DskipTests package; \
    else \
      mvn -B -DskipTests package; \
    fi
FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /src/target/digital-banking-platform-0.1.0.jar app.jar
EXPOSE 8084
ENTRYPOINT ["java","-jar","app.jar"]
