FROM eclipse-temurin:26-jdk-jammy AS builder
WORKDIR /build

COPY auth-lib/mvnw auth-lib/.mvn auth-lib/pom.xml auth-lib/
COPY auth-lib/src auth-lib/src
RUN cd auth-lib && ./mvnw install -DskipTests -B

COPY notification/mvnw notification/.mvn notification/pom.xml notification/
RUN cd notification && ./mvnw dependency:go-offline -B
COPY notification/src notification/src
RUN cd notification && ./mvnw package -DskipTests -B

FROM eclipse-temurin:26-jre-jammy
WORKDIR /app
COPY --from=builder /build/notification/target/*.jar app.jar
EXPOSE 8083
ENTRYPOINT ["java", "-jar", "app.jar"]
