FROM eclipse-temurin:26-jdk-jammy AS builder
WORKDIR /build
COPY gateway/mvnw /build/gateway/mvnw
COPY gateway/.mvn /build/gateway/.mvn
COPY gateway/pom.xml /build/gateway/pom.xml
COPY gateway/src /build/gateway/src
RUN cd gateway && ./mvnw package -DskipTests -B

FROM eclipse-temurin:26-jre-jammy
WORKDIR /app
COPY --from=builder /build/gateway/target/*.jar app.jar
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
