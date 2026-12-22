FROM eclipse-temurin:25-jdk AS build
WORKDIR /build
COPY .mvn .mvn
COPY mvnw pom.xml ./
COPY src src
RUN --mount=type=cache,target=/root/.m2 sh mvnw -B package

FROM eclipse-temurin:25-jre
COPY --from=build /build/target/coupon-*.jar /app.jar
USER 10001:10001
ENTRYPOINT ["java","-jar","/app.jar"]
