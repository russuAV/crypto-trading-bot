# 🛠 Этап сборки
FROM maven:3.9.5-eclipse-temurin-21 AS builder

WORKDIR /app

# Копируем POM и загружаем зависимости (оптимизация кэша)
COPY pom.xml .
RUN mvn dependency:go-offline || echo "Продолжаем без go-offline"

# Копируем исходники и собираем проект
COPY src ./src
RUN mvn clean package -DskipTests -Dcheckstyle.skip

# 🚀 Финальный минимальный образ
FROM eclipse-temurin:21-jdk-alpine

# Добавим поддержку HTTPS (нужно для работы с Bybit API)
RUN apk update && apk add --no-cache ca-certificates && update-ca-certificates

WORKDIR /app

# Копируем JAR из предыдущего этапа
COPY --from=builder /app/target/*-jar-with-dependencies.jar app.jar

# Указываем команду запуска
ENTRYPOINT ["java", "-jar", "app.jar"]