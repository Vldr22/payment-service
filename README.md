[![CI](https://github.com/Vldr22/payment-service/actions/workflows/ci.yml/badge.svg)](https://github.com/Vldr22/payment-service/actions/workflows/ci.yml)
![Java](https://img.shields.io/badge/Java-21-orange)
![Maven](https://img.shields.io/badge/Maven-3.9.12-blue)
![Spring Boot](https://img.shields.io/badge/Spring%20Boot-3.5.16-brightgreen)
![PostgreSQL](https://img.shields.io/badge/PostgreSQL-16-003153)
![Redis](https://img.shields.io/badge/Redis-7-7B001C)
![Stripe Java SDK](https://img.shields.io/badge/Stripe%20Java%20SDK-33.4.2-635BFF)
![OpenAPI](https://img.shields.io/badge/OpenAPI-3.1.0-85EA2D)
![Testcontainers](https://img.shields.io/badge/Testcontainers-1.21.4-purple)
![WireMock](https://img.shields.io/badge/WireMock-3.13.2-purple)
![JaCoCo](https://img.shields.io/badge/JaCoCo-0.8.15-yellow)

# Payment Service

Платёжный сервис с интеграцией Stripe: разовые платежи, подписки с автоматическим списанием
и двухэтапный возврат средств.

## Ключевые особенности

- Разовые платежи новой или сохранённой картой и подписки с автоматическими списаниями.
- Полный возврат по заявке клиента после одобрения сотрудником поддержки.
- Вход клиентов по SMS-коду, сотрудников по email и паролю. JWT передаётся в HttpOnly cookie.

## Архитектура

- Stripe хранит платёжные данные карты. Сервис хранит идентификатор платёжного метода и данные для отображения.
- Ключи идемпотентности Stripe защищают повторы запросов на списание и возврат. PostgreSQL блокирует дубли заявок на полный возврат.
- Сервис проверяет подписи вебхуков Stripe, обновляет статусы операций и пропускает уже обработанные события.

## API

Полная [спецификация OpenAPI в YAML](docs/api-docs.yaml).

**Аутентификация и пароли**

| Метод | Путь | Описание |
|---|---|---|
| POST | `/api/v1/auth/register-client` | Регистрация клиента |
| POST | `/api/v1/auth/sms/send` | Отправка кода подтверждения |
| POST | `/api/v1/auth/sms/verify-client` | Вход клиента по коду |
| POST | `/api/v1/auth/staff/login` | Вход сотрудника |
| PATCH | `/api/v1/auth/staff/set-password` | Установка первичного пароля |
| POST | `/api/v1/auth/logout` | Выход, токен в blacklist |

**Клиент** (`ROLE_USER`)

| Метод | Путь | Описание |
|---|---|---|
| POST | `/api/v1/payments` | Создание платежа |
| POST | `/api/v1/payments/{id}/confirm` | Подтверждение новой картой |
| POST | `/api/v1/payments/{id}/confirm/saved-card` | Подтверждение сохранённой картой |
| GET | `/api/v1/payments/{id}` | Статус платежа |
| POST | `/api/v1/payments/{id}/refund` | Заявка на возврат |
| POST | `/api/v1/cards` | Привязка карты |
| GET | `/api/v1/cards` | Список карт |
| PATCH | `/api/v1/cards/{id}/default` | Карта по умолчанию |
| DELETE | `/api/v1/cards/{id}` | Удаление карты |
| POST | `/api/v1/subscriptions` | Оформление подписки |
| GET | `/api/v1/subscriptions` | Текущая подписка |
| PATCH | `/api/v1/subscriptions/cancel` | Отмена подписки |
| GET | `/api/v1/subscriptions/billing-history` | История списаний |

**Поддержка и администрирование**

| Метод | Путь | Доступ | Описание |
|---|---|---|---|
| GET | `/api/v1/support/refunds/pending` | `ROLE_EMPLOYEE` | Заявки на возврат |
| POST | `/api/v1/support/refunds/{id}/approve` | `ROLE_EMPLOYEE` | Одобрить возврат |
| POST | `/api/v1/support/refunds/{id}/reject` | `ROLE_EMPLOYEE` | Отклонить возврат |
| PATCH | `/api/v1/staff/password` | `ROLE_EMPLOYEE`, `ROLE_ADMIN` | Смена пароля сотрудника |
| POST | `/api/v1/admin/register-employee` | `ROLE_ADMIN` | Создание сотрудника |

**Webhook**

| Метод | Путь | Описание |
|---|---|---|
| POST | `/api/v1/webhooks/stripe` | Приём событий Stripe |

## Тестирование

- **Unit** - Mockito, запуск через Surefire
- **Интеграционные** - Testcontainers с PostgreSQL и WireMock вместо Stripe, запуск через Failsafe
- Тесты идут на реальной схеме, её применяет Flyway

```bash
./mvnw verify
```

[Объединённый отчёт JaCoCo](https://vldr22.github.io/payment-service/) на GitHub Pages.

## Быстрый старт

```bash
git clone https://github.com/Vldr22/payment-service.git
cd payment-service
cp .env.example .env
```

Заполни `.env` тестовыми ключами Stripe, настройками приложения и данными администратора (`ADMIN_*`). Затем запусти Stripe CLI.

```bash
stripe listen --all-snapshot --forward-to localhost:8080/api/v1/webhooks/stripe
```

Скопируй выданный секрет в `STRIPE_WEBHOOK_SECRET` в `.env` и запусти контейнеры в другом терминале.

```bash
docker compose -f docker-compose.dev.yml up --build
```

## Roadmap

- [x] CI на GitHub Actions, защита main, сканирование секретов
- [x] Docker Compose
- [ ] Расширенное управление для администратора: фильтрация платежей, подписок, пользователей
- [ ] Email уведомления о статусе платежей и подписок
- [ ] Полнотекстовый поиск и аналитика по платежам
