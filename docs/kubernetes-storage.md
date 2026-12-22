# ConfigMap и постоянные данные PostgreSQL

Продолжение [развёртывания OrderFlow](kubernetes-deployment.md).
Все команды выполняются из корня проекта с context `kind-orderflow-study`
и namespace `orderflow-study`. Secret `orderflow-secrets` уже создан;
реальные пароли остаются в локальном `.env.k8s.local` и не входят в Git.

## Текущее состояние стенда

- `k8s/app-config.yaml` — обычные настройки приложения.
- `k8s/app.yaml` — Deployment и Service приложения со ссылками на ConfigMap и Secret.
- `k8s/pvc.yaml` — запрос `orderflow-db-data` на 1Gi.
- `k8s/db-pvc-patch.yaml` — strategic merge patch подключения PVC к Deployment `db`.
- `k8s/db-ephemeral.yaml` — прежняя конфигурация временной БД для первоначальной практики.

**После перехода на PVC не применяй `db-ephemeral.yaml` повторно.** Он описывает
`emptyDir`, а не текущее постоянное хранилище. Не используй `apply -f k8s/`:
в каталоге одновременно есть ресурсы и patch, а также прежняя временная конфигурация.

## ConfigMap и Secret

`orderflow-config` содержит строковые значения:

```yaml
data:
  SPRING_DATASOURCE_URL: "jdbc:postgresql://db:5432/orderflow_web"
  SPRING_DATASOURCE_USERNAME: "orderflow"
  SPRING_MAIN_BANNER_MODE: "off"
```

Пароли в ConfigMap не помещаем. В контейнере `app`:

```yaml
envFrom:
  - configMapRef:
      name: orderflow-config
  - secretRef:
      name: orderflow-secrets
```

Прежние явные значения `env` удалены: они перекрывали бы одноимённые значения
из `envFrom`. ConfigMap и Secret не должны определять конфликтующие ключи.

Для первого подключения ConfigMap к уже существующему приложению:

```zsh
kubectl --context kind-orderflow-study apply -f k8s/app-config.yaml
kubectl --context kind-orderflow-study apply -f k8s/app.yaml
kubectl --context kind-orderflow-study -n orderflow-study \
  rollout status deployment/orderflow --timeout=120s
```

Изменение шаблона Pod в `app.yaml` само запускает замену Pod.
БД при этом не меняется. Сборка Maven и Docker для переноса настроек не нужна.

## Проверка обновления настройки без пересборки

В ручной проверке сначала подключили ConfigMap с адресом и пользователем БД.
Затем добавили `SPRING_MAIN_BANNER_MODE: "off"` и применили только ConfigMap:

```zsh
kubectl --context kind-orderflow-study apply -f k8s/app-config.yaml
kubectl --context kind-orderflow-study -n orderflow-study \
  exec deployment/orderflow -- sh -c \
  'echo "SPRING_MAIN_BANNER_MODE=${SPRING_MAIN_BANNER_MODE:-не задано}"'
```

Старый контейнер показал `не задано`: его environment не обновилось.
После перезапуска только приложения:

```zsh
kubectl --context kind-orderflow-study -n orderflow-study \
  rollout restart deployment/orderflow
kubectl --context kind-orderflow-study -n orderflow-study \
  rollout status deployment/orderflow --timeout=120s
kubectl --context kind-orderflow-study -n orderflow-study \
  exec deployment/orderflow -- printenv SPRING_MAIN_BANNER_MODE
kubectl --context kind-orderflow-study -n orderflow-study \
  logs deployment/orderflow --tail=80
```

Получено `off`; приложение запустилось без стартового ASCII-баннера.
Старые уже записанные логи не должны измениться задним числом.
При повторении на уже настроенном стенде значение `off` ожидается сразу:
стадия `не задано` относится к первоначальному добавлению этой настройки.

Изменение ConfigMap с environment требует нового контейнера. Монтирование
конфигурации файлом — другой способ доставки и отдельная политика перечитывания.
Secret не делает Base64 шифрованием или пароль недоступным всем администраторам.
Изменение секрета БД также не меняет автоматически пароль уже инициализированного
PostgreSQL: это отдельная согласованная операция.

## StorageClass, PVC и PV

- **StorageClass** описывает способ выделения хранилища.
- **PVC** запрашивает ресурс для приложения.
- **PV** представляет выделенное хранилище, которое может быть связано с PVC.

```zsh
kubectl --context kind-orderflow-study get storageclass
kubectl --context kind-orderflow-study -n orderflow-study get pvc
```

В проверенном kind доступен `standard (default)`, provisioner
`rancher.io/local-path`, binding mode `WaitForFirstConsumer`, reclaim policy
`Delete`, `ALLOWVOLUMEEXPANSION=false`. Эти значения наблюдались в нашем стенде,
а не обещаются для любого Kubernetes-кластера.

PVC запрашивает `1Gi`, `ReadWriteOnce`, без жёсткого `storageClassName`:
используется default. `WaitForFirstConsumer` позволяет ждать потребителя,
поэтому первоначальный Pending до подключения Pod не считался ошибкой.
При другом StorageClass сначала проверь доступность и события.

## Переход с emptyDir на PVC

**Это подключение нового хранилища, а не перенос данных.** Перед повторением
проверь, что старые данные disposable или отдельно экспортированы.
В нашей практике разрешено потерять прежние учебные товар 401 и заказ 1.
Существующие Docker/Compose базы и volumes не затрагиваются.

Если БД уже использует PVC и данные нужны, этот переход повторно не выполняй.
Узнать подключённый claim без вывода секретов:

```zsh
kubectl --context kind-orderflow-study -n orderflow-study \
  get deployment db \
  -o jsonpath='{.spec.template.spec.volumes[?(@.name=="data")].persistentVolumeClaim.claimName}{"\n"}'
```

Для первоначального перехода:

```zsh
kubectl --context kind-orderflow-study apply -f k8s/pvc.yaml
```

Patch удаляет старый источник через `emptyDir: null` и добавляет
`persistentVolumeClaim.claimName: orderflow-db-data`. Имя volume остаётся `data`,
поэтому прежний `volumeMount` продолжает указывать на него.
`emptyDir: null` важен при слиянии: нельзя оставить у одного volume два источника.
Файл patch применяется через `patch`, не через `apply`:

```zsh
kubectl --context kind-orderflow-study -n orderflow-study \
  patch deployment db --type=strategic --patch-file=k8s/db-pvc-patch.yaml
kubectl --context kind-orderflow-study -n orderflow-study \
  rollout status deployment/db --timeout=120s
kubectl --context kind-orderflow-study -n orderflow-study get pvc
```

Deployment сохраняет `replicas: 1` и `strategy: Recreate`.
Ожидаем готовую БД и `Bound` у `orderflow-db-data`.
В нашей проверке предоставлен PV с capacity 1Gi и access mode RWO.
Запрошенная ёмкость local-path не является доказательством отдельной
настроенной файловой квоты или резервной копии.

Новая БД пустая. После её готовности перезапусти приложение, чтобы Flyway
применил миграции: он работает при старте приложения, а не автоматически
после каждого исчезновения схемы БД.

```zsh
kubectl --context kind-orderflow-study -n orderflow-study \
  rollout restart deployment/orderflow
kubectl --context kind-orderflow-study -n orderflow-study \
  rollout status deployment/orderflow --timeout=120s
kubectl --context kind-orderflow-study -n orderflow-study \
  logs deployment/orderflow --tail=80
```

Проверь четыре миграции и `Started OrderflowWebApplication`.
Не удаляй PVC, Secret или namespace для исправления обычного timeout.
Сначала смотри состояние Pod, PVC и события через get/describe.

## Проверка сохранения конкретной записи

После перезапуска приложения старый туннель к его Pod может оказаться нерабочим.
Используй [инструкцию восстановления port-forward](kubernetes-deployment.md).
Путь и порт не изменились: `http://localhost:8082`.

Если POST вернул `Empty reply from server`, результат записи неизвестен.
После восстановления туннеля сначала прочитай ресурс по известному id;
не повторяй успешное создание вслепую. В нашей проверке GET 501 вернул 404,
после чего товар создали повторным запросом с подтверждённым 201.

```zsh
curl -i -u admin \
  -X POST 'http://localhost:8082/products' \
  -H 'Content-Type: application/json' \
  -d '{"id":501,"name":"Чай PVC","amount":10,"price":210.00}'
```

Используется admin-пароль из `.env.k8s.local`, вводимый по запросу curl.
При повторной практике проверь, нет ли уже товара, или выбери свободный id.
После подтверждённого 201:

```zsh
kubectl --context kind-orderflow-study -n orderflow-study \
  delete pod -l app=orderflow-db
kubectl --context kind-orderflow-study -n orderflow-study \
  rollout status deployment/db --timeout=120s
curl -i -u gleb 'http://localhost:8082/products/501'
```

Удаляем только Pod БД. Deployment создаёт замену с тем же PVC;
приложение и его туннель специально не пересоздаём.
Получен 200: «Чай PVC», amount 10, price 210.00.
Это подтверждает сохранность конкретной записи при замене Pod на этом стенде.

## Что именно доказано

**Репликации не происходило.** Старый и новый Pod использовали одно и то же
хранилище. Мы не создавали вторую копию PostgreSQL или её данных.

`ReadWriteOnce` описывает доступ по узлу, а не универсальный запрет любых
нескольких Pod. Несколько обычных PostgreSQL на одном data directory не станут
репликацией. Не меняй replicas на 2 ради отказоустойчивости.

PVC не равен backup. В локальном kind хранилище связано со стендом;
удаление кластера или Docker storage всё ещё может уничтожить данные.
При reclaim policy Delete удаление claim может привести к удалению
предоставленного хранилища. Нужны отдельная проверенная резервная копия
и процедура восстановления; их в этом упражнении не настраивали.

## Повторное применение к текущему стенду

Для обычных настроек применяй ConfigMap и при изменении environment пересоздавай
только приложение. Для обновления `app.yaml` сначала создай или обнови ConfigMap.

Текущее подключение БД проверяй точечным jsonpath выше. Не возвращай Deployment
на `emptyDir` применением старого bootstrap-файла. Здесь намеренно оставлены
два этапа и отдельный patch; общего безопасного `apply -f k8s/` для них нет.

## Зафиксированный результат

22 декабря 2026 года подтверждены:

- Приложение получает обычные настройки из ConfigMap, пароли — из Secret.
- Добавление настройки в ConfigMap не изменило environment старого контейнера.
- После замены Pod появился `off`, баннер исчез, приложение запустилось;
  JAR и образ не пересобирались.
- PVC прошёл Pending → Bound при появлении потребителя.
- После смены emptyDir на PVC приложение применило миграции к пустой БД.
- Товар 501 создан с 201 и прочитан с 200 после замены Pod БД;
  имя, остаток 10 и цена 210.00 сохранились.

## Источники

- [ConfigMap](https://kubernetes.io/docs/concepts/configuration/configmap/)
- [Persistent volumes](https://kubernetes.io/docs/concepts/storage/persistent-volumes/)
- [Storage classes](https://kubernetes.io/docs/concepts/storage/storage-classes/)
