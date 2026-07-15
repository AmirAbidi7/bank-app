FROM eclipse-temurin:26-jdk-jammy AS auth-lib
WORKDIR /auth-lib
COPY transaction/mvnw mvnw
COPY transaction/.mvn/ .mvn/
COPY auth-lib/pom.xml pom.xml
COPY auth-lib/src src/
RUN ./mvnw install -DskipTests

FROM eclipse-temurin:26-jdk-jammy AS build
WORKDIR /build
COPY --from=auth-lib /root/.m2 /root/.m2
COPY --chmod=0755 transaction/mvnw mvnw
COPY transaction/.mvn/ .mvn/
COPY transaction/pom.xml .
RUN ./mvnw dependency:go-offline -DskipTests
COPY transaction/src src/
RUN ./mvnw package -DskipTests && mv target/*.jar target/app.jar

FROM eclipse-temurin:26-jre-jammy
WORKDIR /app
COPY --from=build /build/target/app.jar app.jar
EXPOSE 8082
ENTRYPOINT ["java", "-jar", "app.jar"]
