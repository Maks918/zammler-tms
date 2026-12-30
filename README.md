# TMS: доставка по городу

Сервис ведёт заказ от заявки клиента до вручения получателю. Требования: [docs/requirements.md](docs/requirements.md).

Сейчас готовы вход, смена пароля и API заказов для клиента, диспетчера и курьера (проверяется через Swagger UI). Готовы экраны клиента, диспетчера и курьера, страница отслеживания для получателя; администрирование пока заглушка.

## Запуск

Нужен только Docker (на Windows это Docker Desktop, он должен быть запущен). В папке проекта:

```powershell
docker compose up --build
```

Первый запуск скачивает образы и зависимости и занимает несколько минут.

| Что | Адрес |
| --- | --- |
| Приложение | http://localhost:8080 |
| Проверка сервера | http://localhost:8080/api/health |
| Swagger UI | http://localhost:8080/api/swagger-ui |
| PostgreSQL | `localhost:5433`, база, пользователь и пароль: `tms` |

Если страница сразу после старта пишет «Нет связи с сервером», подождите несколько секунд и нажмите «Повторить»: бэкенд ещё запускается.

Порты 8080 и 5433 должны быть свободны.

Остановить: `docker compose down`. Остановить и удалить данные: `docker compose down -v`.

Имя базы, пользователя и пароль можно поменять в файле `.env` (образец: `.env.example`). Если база уже создана, сначала удалите данные.

## Тестовые данные

Учётки и 10 заказов создаются при первом запуске, если в базе ещё нет пользователей. Заказы создаются на день первого запуска: чтобы получить свежие на сегодня, удалите данные (`docker compose down -v`) и запустите снова. Пароль у всех `demo123`.

| Роль | Логин |
| --- | --- |
| Администратор | admin@tms.local |
| Диспетчер | dispatcher@tms.local |
| Клиент «Магазин Алма» | shop1@tms.local |
| Клиент «Цветы Медеу» | shop2@tms.local |
| Курьер Арман | courier1@tms.local |
| Курьер Дана | courier2@tms.local |
| Курьер Ерлан (заблокирован, войти не может) | courier3@tms.local |

## Разработка

Нужны Java 21, Node 22 и Docker.

База и бэкенд (порт 8081):

```powershell
docker compose up -d db
cd backend
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=dev,demo"
```

Фронтенд в другом окне (http://localhost:5173, запросы `/api` идут на порт 8081):

```powershell
cd frontend
npm install
npm run dev
```

## Проверки

Тесты бэкенда поднимают PostgreSQL в Docker, поэтому он должен быть запущен:

```powershell
cd backend
.\mvnw.cmd test
```

```powershell
cd frontend
npm run lint
npm run typecheck
npm run build
```
