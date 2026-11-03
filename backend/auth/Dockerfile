FROM eclipse-temurin:26-jdk-jammy AS builder
WORKDIR /build
COPY auth/mvnw /build/auth/mvnw
COPY auth/.mvn /build/auth/.mvn
COPY auth/pom.xml /build/auth/pom.xml
COPY auth/src /build/auth/src
RUN cd auth && ./mvnw dependency:go-offline -B
RUN cd auth && ./mvnw package -DskipTests -B

FROM eclipse-temurin:26-jre-jammy
WORKDIR /app
COPY --from=builder /build/auth/target/*.jar app.jar
EXPOSE 8084
ENTRYPOINT ["java", "-jar", "app.jar"]
