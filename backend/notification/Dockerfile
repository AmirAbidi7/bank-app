FROM eclipse-temurin:26-jdk-jammy AS auth-lib
WORKDIR /auth-lib
COPY notification/mvnw mvnw
COPY notification/.mvn/ .mvn/
COPY auth-lib/pom.xml pom.xml
COPY auth-lib/src src/
RUN ./mvnw install -DskipTests

FROM eclipse-temurin:26-jdk-jammy AS build
WORKDIR /build
COPY --from=auth-lib /root/.m2 /root/.m2
COPY --chmod=0755 notification/mvnw mvnw
COPY notification/.mvn/ .mvn/
COPY notification/pom.xml .
RUN ./mvnw dependency:go-offline -DskipTests
COPY notification/src src/
RUN ./mvnw package -DskipTests && mv target/*.jar target/app.jar

FROM eclipse-temurin:26-jre-jammy
WORKDIR /app
COPY --from=build /build/target/app.jar app.jar
EXPOSE 8083
ENTRYPOINT ["java", "-jar", "app.jar"]
