# Crypto Trading Bot

Java-бот для автоматической торговли криптовалютами на бирже Bybit, использующий технический анализ 
(EMA, объёмы, ATR, тренд BTC) и Telegram-уведомления.

---

## Возможности: 

- 📊 Торговая стратегия: EMA + Volume Oscillator + ATR  
- 📉 Stop-Loss и Take-Profit по ATR  
- 🔁 Динамический трейлинг-стоп (перерасчёт при изменении волатильности)  
- ⛓ Мониторинг открытых позиций и автоматический перевод в безубыток  
- 📩 Telegram-уведомления  
- 📈 Логирование сделок и equity  

---

## Как работает стратегия:

После запуска приложение каждые 15 минут автоматически анализирует рынок по 300+ тикерам 
с суточным оборотом более $500,000.

Анализ происходит по следующим индикаторам:
- 📈 EMA (9 и 26) — определение тренда  
- 📊 Volume Oscillator — фильтрация по активности объёмов  
- 🎯 ATR — оценка волатильности и расчёт стоп-лосса  

Условия входа в сделку:
- 	EMA(9) пересекает EMA(26) вверх или вниз (лонг/шорт)  
- 	Volume Oscillator превышает заданный порог  
-	ATR находится в допустимом диапазоне (рынок не слишком волатилен и не слишком спокоен)  

Управление позицией:
-   🟡 Если цена достигла +2×ATR — активируется трейлинг-стоп  
-	🟢 Если цена достигла +4% — стоп-лосс переводится в безубыток  
-	🔴 Если тренд сменился — бот сам закроет позицию, даже если до стопа не дошло  

Закрытие позиции также может происходить по Take-Profit, если он был установлен.

## 📩 Пример Telegram-уведомлений

Бот не шлёт информацию по каждому действию — он присылает **только критически важные события**:
```
🚨 Не удалось установить стоп-лосс для ENAUSDT после 3 попыток.
Проверь позицию вручную.
```

---

##  Как запустить

1. Переименуй `.env.example` в `.env`
2. Заполни .env своими ключами и параметрами:
    - API ключи Bybit  
    - Telegram токен и chat ID  
    - Сумму на сделку

### Варианты запуска

#### 🔹 Через `main` (IDEA)
Открой проект и запусти класс `CryptoTradingBotApplication.main()`.

#### 🔹 Локально (Maven + Java 21)
```
./mvnw clean package -DskipTests
java -jar target/crypto-trading-bot.jar
```
#### 🔹 Docker
```
docker build -t cryptobot .
docker run -d --name cryptobot --env-file .env cryptobot
```

#### 🔹 Скрипт
```
./redeploy.sh
```

---

## ⚠️ Дисклеймер

- Проект создан в учебных и исследовательских целях.
- Это не финансовый совет. Торговля криптовалютами связана с рисками.
- Используйте API-ключи без права вывода и добавьте .env в .gitignore.


## 👤 Автор

- GitHub: [github.com/russuAV](https://github.com/russuAV)
- Telegram: [@ArtyomVR](https://t.me/ArtyomVR)

---

# Crypto Trading Bot (EN)

A Java-based automated trading bot for Bybit using technical analysis (EMA, volume, ATR, trend BTC) 
and Telegram alerts.

---

## Features

- EMA + Volume Oscillator + ATR strategy  
- ATR-based Stop-Loss and Take-Profit  
- Dynamic trailing stop  
- Break-even stop  
- Position monitoring  
- Telegram alerts  
- Trade & equity logging  

---

## Strategy Overview:
After launch, the bot analyzes the crypto market every 15 minutes across 300+ tickers 
with a 24h volume above $500,000.

It uses the following indicators:
- 📈 EMA (9 and 26) — trend detection  
- 📊 Volume Oscillator — filters weak volume signals  
- 🎯 ATR — for stop-loss placement and volatility filtering  

Entry conditions:
- EMA(9) crosses EMA(26) up/down → long/short  
- Volume Oscillator is above the threshold  
- ATR is within the acceptable range (no extreme volatility or flat market)  

Position management:
- 	🟡 If price moves +2×ATR — trailing stop is activated  
-   🟢 If price reaches +4% — stop-loss moves to breakeven  
- 	🔴 If trend reverses — the bot closes the position, even before stop-loss hits  

The position may also be closed by a predefined Take-Profit if configured.

## 📩 Example Telegram alerts

The bot does not spam — it sends **only critical notifications**:

```
🚨 Не удалось установить стоп-лосс для ENAUSDT после 3 попыток.
Проверь позицию вручную.
```


> ℹ️ Note:  
> The project (code, logs, and Telegram alerts) is in **Russian** by default.  
> English-speaking users can easily adapt it by changing message templates in `TelegramNotifier`  
> and configuration comments
> 
---
## How to Run

1. Rename `.env.example` → `.env`
2. Fill .env:
    - Bybit API keys  
    - Telegram token and chat ID  
    - Trade amount

### Run options
#### 🔹 Via main (IDEA)
Open project and run CryptoTradingBotApplication.main().
#### 🔹 Locally (Maven + Java 21)
```
./mvnw clean package -DskipTests
java -jar target/crypto-trading-bot.jar
```
#### 🔹 Docker
```
docker build -t cryptobot .
docker run -d --name cryptobot --env-file .env cryptobot
```
#### 🔹 Script
```
./redeploy.sh
```

## ⚠️ Disclaimer
- Project is created for educational and research purposes only.
- This is not financial advice. Crypto trading carries high risk.
- Always use API keys without withdrawal rights and add .env to .gitignore.

## 👤 Author
- GitHub: [github.com/russuAV](https://github.com/russuAV)
- Telegram: [@ArtyomVR](https://t.me/ArtyomVR)