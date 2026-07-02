FROM eclipse-temurin:26-jdk-jammy AS build
WORKDIR /build
COPY --chmod=0755 mvnw mvnw
COPY .mvn/ .mvn/
COPY pom.xml .
RUN ./mvnw dependency:go-offline -DskipTests
COPY src src/
RUN ./mvnw package -DskipTests && \
    mv target/*.jar target/app.jar

FROM eclipse-temurin:26-jre-jammy
WORKDIR /app
COPY --from=build /build/target/app.jar app.jar
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
