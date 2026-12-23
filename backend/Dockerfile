FROM openjdk:17-jdk-slim

# 安装 mysql-client，提供 mysqldump 用于网页一键备份
RUN apt-get update && apt-get install -y --no-install-recommends default-mysql-client \
    && rm -rf /var/lib/apt/lists/*

WORKDIR /app

EXPOSE 8080

ENTRYPOINT ["java", "-jar", "app.jar"]
