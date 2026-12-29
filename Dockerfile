FROM eclipse-temurin:17-jdk-alpine
WORKDIR /app
RUN wget -O postgresql.jar https://postgresql.org
COPY HealthWebServer.java .
RUN javac -cp .:postgresql.jar HealthWebServer.java
CMD ["java", "-cp", ".:postgresql.jar", "HealthWebServer"]
