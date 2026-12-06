# Ledger

Ядро кошелька в духе Kaspi Gold: кошельки, пополнения, переводы между людьми. Учебный проект на Java 21 и Spring Boot 4.

Деньги хранятся в long в тиынах. Баланс меняется только через методы кошелька, обычный кошелек не может уйти в минус, а сумма всех кошельков в системе всегда равна нулю: деньги заходят снаружи через системный кошелек EXTERNAL. Правила продублированы в базе через CHECK и UNIQUE, чтобы их нельзя было обойти прямым запросом.

## Стек

Spring Boot 4.1, Spring Data JPA, Hibernate 7, PostgreSQL 17, Flyway, Spring Security как OAuth2 Resource Server, Keycloak 26, Testcontainers, GitHub Actions.

## Как устроена авторизация

Логины и пароли хранит Keycloak, приложение только проверяет его токены: подпись по публичным ключам Keycloak, срок жизни, issuer и audience `ledger-api`. Сессий на сервере нет.

Юзер в нашей базе связан с юзером Keycloak через `keycloak_id` (claim `sub`). При первом `POST /api/me` профиль создается по токену: имя, фамилия, телефон берутся из его claims. Повторный вызов возвращает того же юзера, а если телефон в Keycloak поменялся, переносит новый номер к нам.

| Метод | URL | Ответ |
|---|---|---|
| `POST` | `/api/me` | `201` профиль создан, `200` уже был, `409` телефон занят, `400` телефон не в формате +7XXXXXXXXXX |
| `GET` | `/api/me` | `200` профиль, `404` профиль не активирован |

Без токена или с испорченным токеном любой запрос получает `401`. Ошибки отдаются в формате ProblemDetail (RFC 9457).

## Запуск

Нужны Java 21 и Docker.

1. Скопируй `.env.example` в `.env` и заполни значения. `KEYCLOAK_ISSUER_URI` должен быть `http://localhost:<KEYCLOAK_PORT>/realms/ledger`.
2. Подними Postgres и Keycloak:
   ```bash
   docker compose up -d
   ```
   Realm `ledger` с клиентами и тестовыми юзерами `alice` и `bob` (пароль `qwerty`) импортируется сам из `keycloak/realm-export.json`. Это только для локальной разработки.
3. Запусти приложение:
   ```bash
   ./gradlew bootRun
   ```
4. Получи токен и активируй профиль:
   ```bash
   TOKEN=$(curl -s -X POST http://localhost:<KEYCLOAK_PORT>/realms/ledger/protocol/openid-connect/token \
     -d grant_type=password -d client_id=ledger-cli -d username=alice -d password=qwerty | jq -r .access_token)

   curl -i -X POST -H "Authorization: Bearer $TOKEN" http://localhost:8080/api/me
   ```

## Тесты

```bash
./gradlew test
```

Тесты идут на настоящем Postgres в Testcontainers, Keycloak для них не нужен: токены подкладываются через `jwt()` из spring-security-test. Есть проверки на откат транзакции при ошибке перевода и на то, что сумма всех кошельков остается нулевой.

## Что дальше

REST для кошелька и переводов, защита от lost update при одновременных переводах, идемпотентность запросов.
