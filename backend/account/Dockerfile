FROM eclipse-temurin:26-jdk-jammy AS builder
WORKDIR /build
COPY auth-lib/mvnw /build/auth-lib/mvnw
COPY auth-lib/.mvn /build/auth-lib/.mvn
COPY auth-lib/pom.xml /build/auth-lib/pom.xml
COPY auth-lib/src /build/auth-lib/src
RUN cd auth-lib && ./mvnw install -DskipTests -B
COPY account/mvnw /build/account/mvnw
COPY account/.mvn /build/account/.mvn
COPY account/pom.xml /build/account/pom.xml
COPY account/src /build/account/src
RUN cd account && ./mvnw package -DskipTests -B

FROM eclipse-temurin:26-jre-jammy
WORKDIR /app
COPY --from=builder /build/account/target/*.jar app.jar
EXPOSE 8081
ENTRYPOINT ["java", "-jar", "app.jar"]
