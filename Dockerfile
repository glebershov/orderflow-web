FROM eclipse-temurin:21-jre
WORKDIR /app

ARG JAR_FILE=target/orderflow-web-0.0.1-SNAPSHOT.jar
COPY ${JAR_FILE} /app/app.jar

USER 10001:10001
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
