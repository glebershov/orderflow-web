# Пробы, ресурсы, реплики и откат

## Итог стенда

23 декабря 2026 года на kind `orderflow-study`, в namespace `orderflow-study`,
подтверждены две готовые реплики `orderflow:v3`. PostgreSQL использует прежний
PVC. Учебный образ `v4` применяли для обновления и затем откатили.
Команды ниже выполняются из папки проекта. Секреты и PVC не пересоздаём.

## Actuator и доступ

В `pom.xml` добавлен `spring-boot-starter-actuator` без отдельной версии.
В `application.properties`:

```properties
management.endpoints.web.exposure.include=health
management.endpoint.health.probes.enabled=true
management.endpoint.health.show-details=never
```

SecurityConfig разрешает без входа только GET двух точных маршрутов:
`/actuator/health/liveness` и `/actuator/health/readiness`.
В ручной проверке оба вернули 200 и `{"status":"UP"}`, `/products` без
пароля вернул 401. Общий `/actuator/**` публичным не делали.
Эти группы сами по себе не доказывают доступность PostgreSQL. Liveness
не связываем с БД: при её отказе рестарты всех Java-процессов не исправят БД.

Для нового JAR сначала выполнить `bash ./mvnw -B clean verify`, затем собрать
образ с новым тегом и загрузить его через `kind load docker-image`.
Старые v1/v2 не содержат подготовленных endpoint: они не подходят для отката
Deployment с этими пробами.

## Применение проб и ресурсов

Требуются существующие ConfigMap, Secret, БД и загруженный `orderflow:v3`.
Подготовка описана в [развёртывании](kubernetes-deployment.md) и
[настройках и PVC](kubernetes-storage.md). Для приложения:

```bash
kubectl --context kind-orderflow-study -n orderflow-study apply -f k8s/app-config.yaml
kubectl --context kind-orderflow-study -n orderflow-study apply -f k8s/app.yaml
kubectl --context kind-orderflow-study -n orderflow-study \
  patch deployment orderflow --type=strategic --patch-file k8s/app-probes-patch.yaml
kubectl --context kind-orderflow-study -n orderflow-study \
  rollout status deployment/orderflow --timeout=240s
```

Patch объединяется по имени контейнера `app`. Не применяй его через `apply`.
Файл `app.yaml` содержит две реплики, образ v3 и ссылки на ConfigMap/Secret;
пробы и ресурсы находятся только в patch. Для воспроизведения нужны оба шага.
Не выполняй `apply -f k8s/`: каталог также содержит старую БД с emptyDir.

| Настройка | Значение | Назначение |
|---|---|---|
| Startup | liveness, период 5 s, 36 неудач | Около 180 s на запуск; блокирует остальные пробы до успеха |
| Readiness | readiness, период 5 s, 3 неудачи | Исключает неготовый Pod из готовых получателей трафика Service |
| Liveness | liveness, период 10 s, 3 неудачи | Вызывает перезапуск контейнера при устойчивом сбое |
| Timeout | 2 s для каждой пробы | Время ожидания ответа одной попытки |
| Requests | CPU 100m, память 256Mi | Учитываются при размещении Pod |
| Limits | CPU 1, память 768Mi | CPU может ограничиваться, превышение памяти может привести к OOMKilled |

Это учебные значения, не результат нагрузочного профилирования. JVM использует
память за пределами heap: потоки, metaspace, direct buffers и native allocations.
Нельзя выделять heap весь лимит памяти контейнера.

Проверка фактического Pod:

```bash
kubectl --context kind-orderflow-study -n orderflow-study \
  describe pods -l app=orderflow | sed -n '/Containers:/,/Environment/p'
```

Подтверждены Running, Ready True, Restart Count 0, все три пробы и ресурсы.
Во время старта один запрос startup получил connection refused, затем Pod
успешно запустился без рестартов. Старое событие остаётся в истории.

## Две реплики и восстановление

`replicas: 2` сохранено в `k8s/app.yaml`. При удалении одного Pod ReplicaSet
создал замену; в наблюдении новый Pod прошёл 0/1 Running → 1/1 примерно за 10 s.
Сначала Running означает запущенный контейнер, а не готовность обслуживать API.
Две реплики используют одну PostgreSQL, но не разделяют автоматически HTTP-сессии.
На одном узле обе зависят от его доступности: это не защита от отказа узла.

Для повторения сначала скопируй имя одного Pod из `get pods`, затем:

```bash
kubectl --context kind-orderflow-study -n orderflow-study delete pod ИМЯ_POD
kubectl --context kind-orderflow-study -n orderflow-study get pods -l app=orderflow -w
```

После двух готовых реплик Ctrl+C останавливает только наблюдение.

## Обновление и откат

В учебном v4 `spring.application.name` меняли на `orderflow-web-v4`,
пересобирали JAR, образ и загружали его в kind. В логах обеих реплик
подтверждено новое имя. После упражнения исходное имя возвращено к
`orderflow-web`; существующие образы от редактирования исходников не меняются.
Для следующей сборки используй новый тег, не перезаписывай учебные v3/v4.
ConfigMap не является частью JAR и сама по себе не создаёт новую версию образа.

При наличии ранее собранных образов:

```bash
kind load docker-image orderflow:v4 --name orderflow-study
kubectl --context kind-orderflow-study -n orderflow-study \
  set image deployment/orderflow app=orderflow:v4
kubectl --context kind-orderflow-study -n orderflow-study \
  rollout status deployment/orderflow --timeout=240s
kubectl --context kind-orderflow-study -n orderflow-study \
  logs -l app=orderflow --prefix=true --tail=100 | grep 'Started OrderflowWebApplication'
kubectl --context kind-orderflow-study -n orderflow-study rollout undo deployment/orderflow
kubectl --context kind-orderflow-study -n orderflow-study \
  rollout status deployment/orderflow --timeout=240s
```

`undo` возвращает предыдущую ревизию шаблона Pod, а не обязательно произвольный
нужный тег: перед повторением смотри `rollout history deployment/orderflow`.
В проверенном упражнении предыдущей версией была v3. После отката обе реплики
снова готовы на v3. Миграции и данные БД `undo` не откатывает; совместимость
старого приложения с новой схемой требует отдельного решения.

## Диагностика недоступного образа

При временном `set image deployment/orderflow app=orderflow:v34-typo-study`
две прежние реплики остались 1/1 Running. Третий Pod получил ErrImagePull,
затем ImagePullBackOff. В describe контейнер Waiting, без Container ID;
Events показывают попытку скачать `docker.io/library/orderflow:v34-typo-study`
и отказ `pull access denied`. В данном эксперименте выбран несуществующий тег;
в общем случае такой отказ также требует проверки имени registry и прав.
Java и её пробы ещё не запускались: искать причину в логах приложения рано.
ImagePullBackOff — ожидание перед повторным скачиванием, не падение JVM.

Возврат и проверка:

```bash
kubectl --context kind-orderflow-study -n orderflow-study \
  set image deployment/orderflow app=orderflow:v3
kubectl --context kind-orderflow-study -n orderflow-study \
  rollout status deployment/orderflow --timeout=240s
kubectl --context kind-orderflow-study -n orderflow-study \
  get pods -l app=orderflow \
  -o custom-columns='NAME:.metadata.name,READY:.status.containerStatuses[*].ready,IMAGE:.spec.containers[*].image'
```

Подтверждены две готовые реплики v3; проблемный Pod исчез автоматически.

## Локальный туннель

Port-forward может оборваться после замены выбранного Pod, даже если Service
сохранился. При необходимости подними новый туннель в свободном терминале:

```bash
kubectl --context kind-orderflow-study -n orderflow-study \
  port-forward --address 127.0.0.1 service/orderflow 8083:8080 \
  > /tmp/orderflow-actuator-port-forward.log 2>&1 &
orderflow_actuator_forward_pid=$!
```

Подожди несколько секунд, затем в этом же терминале:

```bash
curl -i 'http://127.0.0.1:8083/actuator/health/liveness'
curl -i 'http://127.0.0.1:8083/actuator/health/readiness'
curl -i 'http://127.0.0.1:8083/products'
```

Ожидаем 200 UP, 200 UP, 401. Если порт занят, сначала проверь
`lsof -nP -iTCP:8083 -sTCP:LISTEN`; при ошибке запуска смотри файл лога.
Туннель к Service не доказывает балансировку между всеми репликами:
port-forward выбирает конкретный Pod. Для остановки своего фонового процесса
в той же вкладке используй `kill "$orderflow_actuator_forward_pid"`.

## Источники

- [Пробы Kubernetes](https://kubernetes.io/docs/tasks/configure-pod-container/configure-liveness-readiness-startup-probes/)
- [Ресурсы контейнеров](https://kubernetes.io/docs/concepts/configuration/manage-resources-containers/)
- [Deployment и откат](https://kubernetes.io/docs/concepts/workloads/controllers/deployment/)
- [Spring Boot Actuator](https://docs.spring.io/spring-boot/reference/actuator/endpoints.html)
