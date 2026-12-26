FROM eclipse-temurin:21-jdk-alpine AS build
WORKDIR /app
COPY .mvn .mvn
COPY mvnw pom.xml ./
RUN chmod +x mvnw && ./mvnw -B dependency:go-offline
COPY src src
RUN ./mvnw -B package -DskipTests

FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
RUN addgroup -S edutrack && adduser -S edutrack -G edutrack
COPY --from=build /app/target/*.jar app.jar
USER edutrack
EXPOSE 8082
ENTRYPOINT ["java", "-jar", "app.jar"]
