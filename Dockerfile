FROM eclipse-temurin:17-jre
WORKDIR /app
COPY target/ai-code-helper-0.0.1-SNAPSHOT.jar app.jar
COPY src/main/resources/docs/ src/main/resources/docs/
EXPOSE 8081
ENTRYPOINT ["java","-jar","app.jar"]