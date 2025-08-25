#!/bin/bash

APP_NAME="real-ema-osc"
CONTAINER_NAME="real-ema-osc"

echo "📦 1. Maven: пересобираем jar..."
mvn clean package -DskipTests

echo "🐳 2. Docker: пересобираем образ..."
docker build -t $APP_NAME .

echo "🧼 3. Docker: удаляем старый контейнер (если есть)..."
docker rm -f $CONTAINER_NAME 2>/dev/null

echo "🚀 4. Docker: запускаем новый контейнер..."
docker run -d \
  --restart=no \
  --env-file .env \
  --name $CONTAINER_NAME \
  $APP_NAME

echo "📋 5. Готово! Текущий статус:"
docker ps --filter "name=$CONTAINER_NAME"