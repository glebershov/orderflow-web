# Docker: сборка и запуск приложения

Инструкции для существующего проекта OrderFlow, macOS с zsh и Docker Desktop.
Здесь описан ручной запуск с существующей БД. Совместный запуск сервисов
описан в [инструкции Compose](compose.md). Образ в registry не публикуется.

## Две вкладки терминала

Все команды выполняются из корня проекта.

- **Сервер** — здесь задаём и экспортируем пароли, запускаем приложение и оставляем его работать.
- **Команды** — здесь выполняем сборку образа, curl и диагностику Docker.

Переменные окружения принадлежат конкретной вкладке и наследуются её дочерними
процессами. После открытия новой вкладки их нужно задать снова. `Ctrl+C`
останавливает приложение, но не удаляет переменные из текущего shell.
Контейнер PostgreSQL работает в фоне и от вкладок терминала не зависит.

## 1. Собрать исполняемый JAR

При работающем Docker Desktop во вкладке **Команды**:

```zsh
mvn clean package
```

Сборка запускает 28 тестов, включая интеграционные с отдельной временной БД
Testcontainers. Рабочая БД и реальные пароли для тестов не нужны.
Ожидается `BUILD SUCCESS` и файл
`target/orderflow-web-0.0.1-SNAPSHOT.jar`.
Spring Boot Maven Plugin добавляет зависимости и загрузчик Spring Boot.
Файл `.jar.original` для запуска не используем.

Перед первой контейнеризацией проверяем JAR во вкладке **Сервер**:

```zsh
java -jar target/orderflow-web-0.0.1-SNAPSHOT.jar
```

Нужны работающий `orderflow-db` и четыре экспортированные переменные из раздела
ниже. Локальный JAR использует `127.0.0.1:5433/orderflow_web` из
`application.properties`. После проверки останови его через `Ctrl+C`, чтобы
освободить порт 8080 для контейнера приложения.

## 2. Собрать образ

Во вкладке **Команды**:

```zsh
docker build -t orderflow:v1 .
```

Dockerfile использует `eclipse-temurin:21-jre`, копирует конкретный JAR в
`/app/app.jar` и запускает его через `java -jar` от UID/GID `10001:10001`.
`EXPOSE 8080` описывает порт, публикацию выполняет `docker run -p`.
`.dockerignore` исключает Git, настройки редактора, `.env`, `.env.*` и логи;
папка `target` доступна для `COPY`.

После изменения Java-кода сначала пересобираем JAR, затем образ и пересоздаём
контейнер приложения. Сборка нового образа не обновляет уже работающий контейнер.
Для повторной сборки неизменённого JAR с другим тегом:

```zsh
docker build -t orderflow:v2 .
```

При неизменённых инструкциях и входных файлах шаги используют кеш (`CACHED`).
Тег базового образа изменяем: для строгого воспроизведения окружения нужно
отдельно зафиксировать проверенный digest. Учебная повторная сборка не является
гарантией побитовой идентичности всех метаданных образа.

## 3. Сеть существующей БД

Во вкладке **Команды** проверь состояние и сети без вывода секретов:

```zsh
docker ps -a --filter name=^/orderflow-db$ --format 'name={{.Names}} status={{.Status}} ports={{.Ports}}'
docker inspect --format '{{range $name, $network := .NetworkSettings.Networks}}{{printf "network=%s aliases=%v\n" $name $network.Aliases}}{{end}}' orderflow-db
```

Если БД остановлена, выполни `docker start orderflow-db`.
Если сеть `orderflow-net` ещё не создана, создай её:

```zsh
docker network create orderflow-net
```

Если БД ещё не подключена к этой сети:

```zsh
docker network connect orderflow-net orderflow-db
```

Эти две операции выполняются один раз; после перезапуска контейнера подключение
сохраняется. Уже существующую сеть и подключение создавать повторно не нужно.
Дополнительное подключение не требует удаления контейнера или volume.

В пользовательской сети контейнер доступен по имени `orderflow-db`, даже если
в точечном выводе inspect показано `aliases=[]`.
Из приложения используем `orderflow-db:5432`.
Адрес `127.0.0.1:5433` предназначен для доступа с Mac. Внутри контейнера
`127.0.0.1` указывает на этот контейнер.

## 4. Пароли и запуск

Во вкладке **Сервер** задавай пароли командами по одной: выполни `read`, введи
пароль, нажми Enter, затем переходи к следующей команде. Ввод скрыт.

```zsh
read -s "ORDERFLOW_DB_PASSWORD?Пароль PostgreSQL: "; echo
read -s "ORDERFLOW_USER1_PASSWORD?Пароль gleb: "; echo
read -s "ORDERFLOW_USER2_PASSWORD?Пароль student: "; echo
read -s "ORDERFLOW_ADMIN_PASSWORD?Пароль admin: "; echo
export ORDERFLOW_DB_PASSWORD ORDERFLOW_USER1_PASSWORD ORDERFLOW_USER2_PASSWORD ORDERFLOW_ADMIN_PASSWORD
```

Если переменные уже экспортированы в этой вкладке, повторный ввод не требуется.
Запуск в той же вкладке:

```zsh
docker run --rm \
  --name orderflow-api \
  --network orderflow-net \
  -p 127.0.0.1:8080:8080 \
  -e SPRING_DATASOURCE_URL=jdbc:postgresql://orderflow-db:5432/orderflow_web \
  -e ORDERFLOW_DB_PASSWORD \
  -e ORDERFLOW_USER1_PASSWORD \
  -e ORDERFLOW_USER2_PASSWORD \
  -e ORDERFLOW_ADMIN_PASSWORD \
  orderflow:v1
```

`-e ИМЯ` передаёт экспортированное значение из текущего shell. Пароли не пишем
в Dockerfile, аргументы сборки или Git. Переменные окружения контейнера могут
быть доступны пользователю с доступом к Docker: не публикуем полный `docker inspect`.
`SPRING_DATASOURCE_URL` переопределяет адрес из `application.properties`.
Порт опубликован только на loopback Mac. Дождись `Started OrderflowWebApplication`
и оставь вкладку работать. Все HTTP-запросы выполняй во вкладке **Команды**.

## 5. Проверка и диагностика

Во вкладке **Команды**:

```zsh
curl -i -u gleb 'http://localhost:8080/products'
docker ps --filter name=^/orderflow-api$ --format 'name={{.Names}} status={{.Status}} ports={{.Ports}}'
docker exec orderflow-api java -version
```

curl запросит пароль gleb. Ожидается 200, статус `Up` и Java 21 внутри контейнера.
Команды создания и чтения заказов требуют `-u gleb`; форму JSON смотри в
[запросах заказов](order-requests.md), учитывая исторические цены и статусы
в этом документе.

- `401` — приложение отвечает, но вход не пройден; проверь логин, пароль и раскладку.
- `curl: (7)` — нет доступного сервера по указанному адресу; проверь `docker ps -a`.
- `Connection refused` при подключении к БД — проверь адрес, порт и готовность PostgreSQL.
- `password authentication failed` PostgreSQL — проверь учётные данные БД.
- Занятый порт 8080 — останови предыдущий локальный запуск или контейнер приложения.

Для изучения неверного адреса запускаем отдельный контейнер во вкладке **Сервер**,
после остановки основного через `Ctrl+C`. Пароли остаются в этой вкладке.
Порт не публикуем и `--rm` не используем, чтобы сохранить логи после завершения:

```zsh
docker run --name orderflow-api-bad-db \
  --network orderflow-net \
  -e SPRING_DATASOURCE_URL=jdbc:postgresql://127.0.0.1:5432/orderflow_web \
  -e ORDERFLOW_DB_PASSWORD \
  -e ORDERFLOW_USER1_PASSWORD \
  -e ORDERFLOW_USER2_PASSWORD \
  -e ORDERFLOW_ADMIN_PASSWORD \
  orderflow:v1
```

После завершения во вкладке **Команды**:

```zsh
docker ps -a --filter name=^/orderflow-api-bad-db$ --format 'name={{.Names}} status={{.Status}}'
docker logs --tail 15 orderflow-api-bad-db
docker rm orderflow-api-bad-db
```

Ожидаем `Exited (1)` и `Connection refused`: приложение обращается к самому себе,
где PostgreSQL не запущен. После диагностики повтори правильный запуск из раздела 4
во вкладке **Сервер**, затем запрос каталога во вкладке **Команды**.

## Проверенный результат

В ручной практике 16 декабря 2026 года подтверждены:

- `mvn clean package`: 28 тестов, 0 ошибок, 0 пропусков, `BUILD SUCCESS`.
- Локальный запуск JAR, сборка `orderflow:v1`, Java 21 в контейнере.
- Каталог через контейнер приложения: 200.
- Создание заказа 16 от gleb: 201; чтение: 200, чай 2 × 200.00,
  кофе 1 × 250.00, total 650.00. При повторении id и цены могут отличаться.
- Неверный адрес БД: `Exited (1)`, сохранённые логи с `Connection refused`;
  учебный контейнер удалён, правильный запуск и каталог повторно проверены.
- Повторная сборка того же JAR с тегом `v2`: кеш шагов `WORKDIR` и `COPY`.

## Остановка и хранение данных

`Ctrl+C` во вкладке **Сервер** останавливает приложение. Из-за `--rm` его контейнер
удаляется; образ остаётся, следующий запуск выполняется снова через `docker run`.
При необходимости отдельно останови БД: `docker stop orderflow-db`.

Образ содержит Java и JAR. Volume `orderflow-pgdata` содержит файлы PostgreSQL,
включая товары и заказы. Переменные окружения задают настройки и пароли запуска.
Удаление контейнера приложения не удаляет заказы в БД. Рабочий volume не удаляем.
