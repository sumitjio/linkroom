FROM node:22-alpine AS ui
WORKDIR /app
COPY frontend/package*.json ./
RUN npm ci
COPY frontend/ ./
RUN npm run build

FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app/backend
COPY backend/pom.xml ./
COPY backend/src ./src
COPY --from=ui /app/dist /app/frontend/dist
RUN mvn -B -DskipTests package

FROM eclipse-temurin:21-jre
WORKDIR /app
RUN groupadd --system linkloom && useradd --system --gid linkloom linkloom
COPY --from=build /app/backend/target/linkloom-1.0.0.jar ./linkloom.jar
USER linkloom
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/linkloom.jar"]
