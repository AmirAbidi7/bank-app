FROM eclipse-temurin:26-jdk-jammy AS builder
WORKDIR /build

COPY auth-lib/mvnw auth-lib/.mvn auth-lib/pom.xml auth-lib/
COPY auth-lib/src auth-lib/src
RUN cd auth-lib && ./mvnw install -DskipTests -B

COPY account/mvnw account/.mvn account/pom.xml account/
RUN cd account && ./mvnw dependency:go-offline -B
COPY account/src account/src
RUN cd account && ./mvnw package -DskipTests -B

FROM eclipse-temurin:26-jre-jammy
WORKDIR /app
COPY --from=builder /build/account/target/*.jar app.jar
EXPOSE 8081
ENTRYPOINT ["java", "-jar", "app.jar"]
