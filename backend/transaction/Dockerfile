FROM eclipse-temurin:26-jdk-jammy AS builder
WORKDIR /build

COPY auth-lib/mvnw auth-lib/.mvn auth-lib/pom.xml auth-lib/
COPY auth-lib/src auth-lib/src
RUN cd auth-lib && ./mvnw install -DskipTests -B

COPY transaction/mvnw transaction/.mvn transaction/pom.xml transaction/
RUN cd transaction && ./mvnw dependency:go-offline -B
COPY transaction/src transaction/src
RUN cd transaction && ./mvnw package -DskipTests -B

FROM eclipse-temurin:26-jre-jammy
WORKDIR /app
COPY --from=builder /build/transaction/target/*.jar app.jar
EXPOSE 8082
ENTRYPOINT ["java", "-jar", "app.jar"]
