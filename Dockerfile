# 阶段一：用 Maven 镜像编译打包
FROM maven:3.9-eclipse-temurin-25 AS build
WORKDIR /build
COPY pom.xml .
COPY src ./src
RUN mvn -B -DskipTests package

# 阶段二：只保留运行需要的 JRE 和 jar 包
FROM eclipse-temurin:25-jre
WORKDIR /app
COPY --from=build /build/target/shortlink-0.0.1-SNAPSHOT.jar app.jar
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
