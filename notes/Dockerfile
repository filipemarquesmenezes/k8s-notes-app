FROM eclipse-temurin:25-jdk AS builder
WORKDIR /workspace/notes

COPY gradlew settings.gradle build.gradle ./
COPY gradle ./gradle
RUN chmod +x gradlew && ./gradlew dependencies --no-daemon

COPY src ./src
RUN ./gradlew bootJar -x test --no-daemon

FROM eclipse-temurin:25-jre
WORKDIR /opt/k8s-notes

RUN groupadd --system notesgrp && useradd --system --gid notesgrp notesusr
COPY --from=builder /workspace/notes/build/libs/*.jar /opt/k8s-notes/notes-service.jar
RUN chown -R notesusr:notesgrp /opt/k8s-notes

USER notesusr
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/opt/k8s-notes/notes-service.jar"]
