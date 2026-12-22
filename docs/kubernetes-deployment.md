# OrderFlow в локальном Kubernetes

Развёртывание готового образа в kind на macOS ARM64. Команды рассчитаны на
корень проекта, context `kind-orderflow-study` и namespace `orderflow-study`.
Подготовка кластера и первые проверки nginx:
[локальный Kubernetes с kind](kubernetes.md).

**Эта инструкция описывает первоначальный запуск с временной БД.** Текущий
стенд уже переведён на PVC и ConfigMap: [настройки и сохранность данных](kubernetes-storage.md).
После перехода на PVC не применяй старый `db-ephemeral.yaml` повторно:
он вернёт volume на emptyDir. Для существующего стенда сначала следуй
разделу повторного применения в новой инструкции.

## Что запускается и где находятся данные

| Объект | Назначение |
|---|---|
| Deployment `orderflow` | Один Pod приложения из `orderflow:v1` |
| Service `orderflow` | ClusterIP, порт 8080 → порт 8080 приложения |
| Deployment `db` | Один Pod PostgreSQL 17 со стратегией Recreate |
| Service `db` | ClusterIP, порт 5432 → порт 5432 PostgreSQL |
| Secret `orderflow-secrets` | Четыре переменные с учебными паролями |
| Volume `data` с emptyDir | Временные файлы PostgreSQL внутри жизни Pod БД |

**Данные этой БД временные.** `emptyDir` переживает перезапуск контейнера в том
же Pod, но удаляется вместе с Pod. Пересоздание Pod БД, удаление её Deployment,
namespace или кластера может привести к потере этих данных.
`Recreate` при изменении шаблона Deployment также создаёт замену Pod.
Применение неизменённого манифеста само по себе не означает обязательной замены.
В первоначальной практике использовались только синтетические записи.
Подключение постоянного хранилища выполнено отдельно и описано по ссылке выше.

Существующие Docker-контейнер `orderflow-db`, volume `orderflow-pgdata` и окружение
Compose с `orderflow-compose_compose-pgdata` независимы от этой БД. Старая база
`orderflow` здесь не используется; новая БД называется `orderflow_web`.
Данные прежних окружений автоматически не переносятся.

## Проверка кластера и образа

При работающем Docker Desktop:

```zsh
kubectl --context kind-orderflow-study get nodes
kubectl --context kind-orderflow-study get namespace orderflow-study
docker image inspect orderflow:v1 --format 'Теги={{.RepoTags}} Архитектура={{.Architecture}}'
```

Ожидаем `Ready`, namespace `Active` и подходящую архитектуру образа.
Если кластера или namespace нет, сначала пройди инструкцию подготовки стенда.
Повторно создавать существующий кластер не нужно.

Если JAR или образ ещё не собраны либо Java-код менялся:

```zsh
bash ./mvnw -B package
docker build -t orderflow:v1 .
```

Затем загрузи образ в runtime узла kind:

```zsh
kind load docker-image orderflow:v1 --name orderflow-study
```

Образ Docker на Mac не становится автоматически доступным внутри kind.
Kubernetes не выполняет Maven и не читает Dockerfile для сборки приложения.
В `k8s/app.yaml` указан тот же тег и `imagePullPolicy: IfNotPresent`.
При обновлениях предпочитай новый точный тег: повторная загрузка того же имени
не обновляет уже запущенный контейнер автоматически.

## Локальные пароли и Secret

Создай в корне `.env.k8s.local` и заполни значения:

```dotenv
ORDERFLOW_DB_PASSWORD=
ORDERFLOW_USER1_PASSWORD=
ORDERFLOW_USER2_PASSWORD=
ORDERFLOW_ADMIN_PASSWORD=
```

Назначение: пароль новой БД, затем пользователей gleb, student и admin.
Значения вписываются без пробелов вокруг `=` и без окружающих кавычек:
`kubectl --from-env-file` может сохранить кавычки как часть пароля.
Это не файл подстановки Compose; shell-переменные не перекрывают напрямую
содержимое файла при этом способе создания Secret.

```zsh
chmod 600 .env.k8s.local
git check-ignore .env.k8s.local
```

Ожидается имя файла в выводе check-ignore. `.gitignore` и `.dockerignore`
исключают `.env.*`. Реальные значения в Git и YAML не записываем.
Для первого создания Secret:

```zsh
kubectl --context kind-orderflow-study -n orderflow-study \
  create secret generic orderflow-secrets --from-env-file=.env.k8s.local
```

Ожидается `secret/orderflow-secrets created`. При `AlreadyExists` не удаляй
Secret ради повторения инструкции: обновление значений — отдельная операция,
требующая согласования с уже инициализированной БД и перезапуска потребителей.
Не публикуй файл, kubeconfig или `kubectl get secret -o yaml/json`.
Название Secret не означает шифрование его данных само по себе;
подробная настройка доступа и хранения требует отдельной конфигурации.

В app переменные передаются через `envFrom.secretRef`. В PostgreSQL нужен
другой ожидаемый образу ключ окружения — `POSTGRES_PASSWORD`; значение берётся
через `secretKeyRef` из `ORDERFLOW_DB_PASSWORD` того же Secret.

## Порядок запуска

Сначала Secret и БД, затем приложение. Kubernetes не предоставляет прямую
замену Compose `depends_on`. Подключение может стать недоступным и после
первоначального успешного старта.

```zsh
kubectl --context kind-orderflow-study apply -f k8s/db-ephemeral.yaml
kubectl --context kind-orderflow-study -n orderflow-study \
  rollout status deployment/db --timeout=120s
```

Дождись `deployment "db" successfully rolled out`.
БД имеет readiness-проверку `pg_isready`; она проверяет готовность принимать
подключения, но не полный контракт приложения и не все учётные данные.

```zsh
kubectl --context kind-orderflow-study apply -f k8s/app-config.yaml
kubectl --context kind-orderflow-study apply -f k8s/app.yaml
kubectl --context kind-orderflow-study -n orderflow-study \
  rollout status deployment/orderflow --timeout=120s
kubectl --context kind-orderflow-study -n orderflow-study \
  logs deployment/orderflow --tail=50
```

Проверь `Started OrderflowWebApplication`, подключение к
`jdbc:postgresql://db:5432/orderflow_web` и применение или валидацию четырёх
миграций Flyway. У приложения пока нет readiness/startup/liveness-проб,
поэтому успешный rollout ещё не доказывает готовность API.

В текущем `app.yaml` обычные настройки приходят из `orderflow-config`,
пароли — из `orderflow-secrets`. Поэтому ConfigMap создаём до app.
`SPRING_DATASOURCE_URL` и `SPRING_DATASOURCE_USERNAME` переопределяют настройки
из `application.properties`. `db` здесь — Kubernetes Service в namespace,
а не имя Docker-контейнера или сервиса другого окружения.
Selector и labels `app: orderflow` связывают Service с Pod приложения;
`app: orderflow-db` — Service БД с её Pod.

## Доступ с Mac в одной вкладке

Используем 8082, чтобы не путать API с Compose на 8080 и nginx на 8081.
Сначала проверь, свободен ли локальный порт:

```zsh
lsof -nP -iTCP:8082 -sTCP:LISTEN
```

Если вывода нет, запусти туннель в фоне:

```zsh
kubectl --context kind-orderflow-study -n orderflow-study \
  port-forward --address 127.0.0.1 service/orderflow 8082:8080 \
  > /tmp/orderflow-api-port-forward.log 2>&1 &
orderflow_forward_pid=$!
```

Дождись `Forwarding from` в логе, затем выполни HTTP-запрос:

```zsh
cat /tmp/orderflow-api-port-forward.log
curl -i -u gleb 'http://localhost:8082/products'
```

curl запросит пароль gleb из `.env.k8s.local`. Ожидается 200; в новой БД
каталог пуст. Подстановка пароля в команду не нужна.
ClusterIP предназначен для внутрикластерного доступа; port-forward предоставляет
локальный туннель к выбранному Pod. Это не внешняя публикация и не проверка
Ingress или всех сетевых свойств Service.

Остановка туннеля в той же вкладке:

```zsh
kill "$orderflow_forward_pid"
```

Pod приложения продолжает работать. При смене вкладки переменной PID там может
не быть: найди listener через lsof и сначала проверь владельца процесса.
После замены выбранного Pod туннель может понадобиться запустить заново.

## Товар и заказ через API

Создание товара разрешено admin:

```zsh
curl -i -u admin \
  -X POST 'http://localhost:8082/products' \
  -H 'Content-Type: application/json' \
  -d '{"id":401,"name":"Чай Kubernetes","amount":10,"price":190.00}'
```

Ожидается 201. При повторении с существующим id получишь 409; выбери свободный
id и используй его далее, не удаляя прежние записи.
Заказ создаётся от gleb:

```zsh
curl -i -u gleb \
  -X POST 'http://localhost:8082/orders' \
  -H 'Content-Type: application/json' \
  -d '{"items":[{"productId":401,"quantity":2}]}'
```

Ожидается 201, ownerUsername gleb и id заказа. Не повторяй успешный POST только
ради повторного просмотра ответа: это создаст ещё один заказ.
Прочитай id из ответа; в нашей проверке это был 1:

```zsh
curl -i -u gleb 'http://localhost:8082/orders/1'
```

Ожидается 200, productId 401, quantity 2, unitPrice 190.00 и total 380.00.
При другом id подставь фактический. Используются пароли Kubernetes-окружения,
а не обязательно прежние пароли Compose. CSRF соответствует текущему приложению:
отключён для учебного клиента curl; перед браузерным интерфейсом решение пересматриваем.

## Диагностика неверного тега

Для проверки используем отдельный учебный Deployment; OrderFlow и БД не меняем.
Не создавай его повторно, если такой объект уже есть: сначала проверь состояние.

```zsh
kubectl --context kind-orderflow-study -n orderflow-study \
  create deployment image-check --image=nginx:stable-alpine-typo-study
kubectl --context kind-orderflow-study -n orderflow-study \
  get pods -l app=image-check
kubectl --context kind-orderflow-study -n orderflow-study \
  describe pods -l app=image-check
```

Тег намеренно неверный. Возможны сначала `ContainerCreating`, затем `ErrImagePull`
и `ImagePullBackOff`. В Events проверяем точную причину; в нашей проверке было
`not found` для этого тега. Логов nginx ещё нет, потому что процесс не стартовал.
Не всякий ImagePullBackOff означает опечатку: бывают отказы registry, доступа и сети.

Исправление и проверка:

```zsh
kubectl --context kind-orderflow-study -n orderflow-study \
  set image deployment/image-check nginx=nginx:stable-alpine
kubectl --context kind-orderflow-study -n orderflow-study \
  rollout status deployment/image-check --timeout=120s
```

После успешного rollout удали только учебный объект:

```zsh
kubectl --context kind-orderflow-study -n orderflow-study delete deployment image-check
```

## Подтверждённый результат

В ручной проверке 21 декабря 2026 года:

- Узел kind — Ready; `orderflow:v1` имеет архитектуру arm64 и загружен в узел.
- Secret создан из локального файла, файл исключён из Git.
- БД успешно развёрнута; приложение подключилось к PostgreSQL 17.12 через db:5432.
- Flyway применил четыре миграции к пустой схеме; приложение завершило запуск.
- GET каталога через 8082: 200 и пустой content.
- Создан товар 401: 201. Создан заказ 1 от gleb: 201.
- Чтение заказа: 200, две единицы по 190.00, total 380.00.
- Неверный тег отдельного nginx дал ErrImagePull/ImagePullBackOff и not found в Events.
- После исправления тега rollout успешен; image-check удалён.

Это проверка учебного стенда с временными данными, а не высокой доступности БД,
сохранности после замены Pod, внешней публикации или готовности к production.
Кластер, namespace, Secret, OrderFlow и БД сохраняем для последующей работы.
