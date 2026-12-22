FROM eclipse-temurin:25-jdk AS build
WORKDIR /build
COPY .mvn .mvn
COPY mvnw pom.xml ./
COPY src src
RUN sh mvnw -B package

FROM eclipse-temurin:25-jre
COPY --from=build /build/target/coupon-*.jar /app.jar
USER 10001:10001
ENTRYPOINT ["java","-jar","/app.jar"]
