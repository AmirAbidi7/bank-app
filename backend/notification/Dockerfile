FROM eclipse-temurin:26-jdk-jammy AS builder
WORKDIR /build

COPY auth-lib/mvnw /build/auth-lib/mvnw
COPY auth-lib/.mvn /build/auth-lib/.mvn
COPY auth-lib/pom.xml /build/auth-lib/pom.xml
COPY auth-lib/src /build/auth-lib/src
RUN cd auth-lib && ./mvnw install -DskipTests -B

COPY notification/mvnw /build/notification/mvnw
COPY notification/.mvn /build/notification/.mvn
COPY notification/pom.xml /build/notification/pom.xml
COPY notification/src /build/notification/src
RUN cd notification && ./mvnw package -DskipTests -B

FROM eclipse-temurin:26-jre-jammy
WORKDIR /app
COPY --from=builder /build/notification/target/*.jar app.jar
EXPOSE 8083
ENTRYPOINT ["java", "-jar", "app.jar"]
