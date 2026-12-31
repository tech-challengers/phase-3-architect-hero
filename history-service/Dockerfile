FROM maven:3.9-eclipse-temurin-25 AS build

WORKDIR /workspace
COPY . .
RUN mvn --batch-mode --no-transfer-progress \
    --projects history-service \
    --also-make \
    --define maven.test.skip=true \
    --define spring-boot.repackage.skip=true \
    package \
    org.apache.maven.plugins:maven-dependency-plugin:3.8.1:copy-dependencies \
    --define includeScope=runtime

FROM eclipse-temurin:25-jre-alpine

WORKDIR /app
COPY --from=build --chown=10001:10001 /workspace/history-service/target/history-service-*.jar /app/app.jar
COPY --from=build --chown=10001:10001 /workspace/history-service/target/dependency/ /app/lib/

USER 10001
EXPOSE 8085
ENTRYPOINT ["java", "-cp", "/app/app.jar:/app/lib/*", "br.com.architecthero.history.HistoryServiceApplication"]
