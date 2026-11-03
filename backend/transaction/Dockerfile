FROM eclipse-temurin:26-jdk-jammy AS builder
WORKDIR /build

COPY auth-lib/mvnw /build/auth-lib/mvnw
COPY auth-lib/.mvn /build/auth-lib/.mvn
COPY auth-lib/pom.xml /build/auth-lib/pom.xml
COPY auth-lib/src /build/auth-lib/src
RUN cd auth-lib && ./mvnw install -DskipTests -B

COPY transaction/mvnw /build/transaction/mvnw
COPY transaction/.mvn /build/transaction/.mvn
COPY transaction/pom.xml /build/transaction/pom.xml
COPY transaction/src /build/transaction/src
RUN cd transaction && ./mvnw package -DskipTests -B

FROM eclipse-temurin:26-jre-jammy
WORKDIR /app
COPY --from=builder /build/transaction/target/*.jar app.jar
EXPOSE 8082
ENTRYPOINT ["java", "-jar", "app.jar"]
