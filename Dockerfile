FROM eclipse-temurin:17-jdk-alpine
WORKDIR /app
RUN HOST="repo1.maven.org" && PATH_JAR="/maven2/org/postgresql/postgresql/42.7.4/postgresql-42.7.4.jar" && wget -O postgresql.jar "https://${HOST}${PATH_JAR}"
COPY HealthWebServer.java .
RUN javac -cp .:postgresql.jar HealthWebServer.java
CMD ["java", "-cp", ".:postgresql.jar", "HealthWebServer"]
