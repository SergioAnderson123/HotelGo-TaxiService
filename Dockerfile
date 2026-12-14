FROM maven:3.9-eclipse-temurin-17 AS build
LABEL authors="Sergio"

WORKDIR /src

COPY pom.xml .
RUN mvn dependency:go-offline

COPY src ./src
RUN mvn package -Dmaven.test.skip=true

FROM eclipse-temurin:17-jre
WORKDIR /app

COPY --from=build /src/target/*.jar app.jar

# La app corre con un usuario sin privilegios, no como root
RUN useradd --system --no-create-home appuser
USER appuser

EXPOSE 8080
ENTRYPOINT ["java", "-jar" , "app.jar"]