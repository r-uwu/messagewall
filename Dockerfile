FROM gradle:8.14.3-jdk17 AS build
USER root
RUN mkdir -p /app && chown gradle:gradle /app
USER gradle
WORKDIR /app
COPY --chown=gradle:gradle build.gradle settings.gradle ./
COPY --chown=gradle:gradle src ./src
RUN gradle --no-daemon bootJar

FROM eclipse-temurin:17-jre
RUN groupadd --system app && useradd --system --gid app app
WORKDIR /app
COPY --from=build /app/build/libs/messagewall-1.0.0.jar /app/app.jar
USER app
ENV SERVER_ADDRESS=0.0.0.0 COOKIE_SECURE=true
EXPOSE 8080
ENTRYPOINT ["java","-jar","/app/app.jar"]
