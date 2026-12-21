# Локальный Kubernetes с kind

Учебный стенд на macOS ARM64 с Docker Desktop. Здесь описана подготовка
кластера и отдельная практика nginx. Развёртывание приложения с БД:
[OrderFlow в локальном Kubernetes](kubernetes-deployment.md).

## Объекты и желаемое состояние

| Объект | Назначение |
|---|---|
| Node | Узел, на котором выполняются Pod; в kind это контейнер Docker |
| Pod | Единица размещения одного или нескольких контейнеров с общей сетью |
| Deployment | Описывает шаблон Pod и желаемое число экземпляров, управляет ReplicaSet |
| ReplicaSet | Поддерживает нужное количество Pod по селектору меток |
| Service | Предоставляет стабильную сетевую точку для выбранных Pod |
| Namespace | Пространство имён объектов внутри кластера |

Control plane принимает запросы и управляет состоянием кластера. В нашем
одноузловом стенде узел control-plane также выполняет учебный Pod nginx.
Namespace сам по себе не обеспечивает полную сетевую или защитную изоляцию.
Service в практике nginx не создавался: доступ проверяем через port-forward.
В развёртывании OrderFlow сервисы приложения и БД описаны отдельно.

```text
Deployment hello
└── ReplicaSet hello-…
    └── Pod hello-…-…
        └── контейнер nginx
```

При удалении Pod ReplicaSet создаёт замену. Это новый объект, имя и IP могут
измениться. Два Pod на одном узле не защищают от потери самого узла.
Остановка port-forward закрывает только локальный туннель: существующий Pod
остаётся работать, поэтому создавать замену из-за остановки туннеля не нужно.

## Инструменты и создание кластера

Нужны работающий Docker Desktop, kind и kubectl. Сначала проверь наличие:

```zsh
command -v kind
command -v kubectl
kind version
kubectl version --client
```

Если kind ещё не установлен, при наличии Homebrew:

```zsh
brew install kind
```

Повторно устанавливать уже имеющиеся инструменты не требуется.
Посмотри существующие кластеры:

```zsh
kind get clusters
```

Если `orderflow-study` ещё нет, создай его один раз:

```zsh
kind create cluster --name orderflow-study --wait 120s
```

Проверь узел:

```zsh
kubectl --context kind-orderflow-study get nodes
```

Ожидается `orderflow-study-control-plane` со статусом `Ready`.
В kind узел работает внутри Docker Desktop, поэтому ресурсы ограничены Mac.

## Context и namespace

Context содержит настройки кластера, пользователя и namespace по умолчанию.
В командах явно выбираем `--context kind-orderflow-study`, чтобы не зависеть
от случайного текущего context. `-n` — сокращение от `--namespace`.

```zsh
kubectl config get-contexts
kubectl --context kind-orderflow-study get namespaces
```

Если namespace `orderflow-study` ещё не создан:

```zsh
kubectl --context kind-orderflow-study create namespace orderflow-study
```

Проверка:

```zsh
kubectl --context kind-orderflow-study get namespace orderflow-study
```

Ожидается `Active`. Повторный `create` может вернуть `AlreadyExists`;
это не причина удалять namespace или кластер.
Не публикуй kubeconfig: он может содержать данные доступа к кластеру.

## Запуск nginx и просмотр состояния

Посмотри существующие Deployment:

```zsh
kubectl --context kind-orderflow-study -n orderflow-study get deployments
```

Если `hello` ещё нет:

```zsh
kubectl --context kind-orderflow-study -n orderflow-study \
  create deployment hello --image=nginx:stable-alpine
```

Проверь всю цепочку и метки:

```zsh
kubectl --context kind-orderflow-study -n orderflow-study \
  get deployment,replicaset,pod -l app=hello -o wide
```

Ожидается один доступный экземпляр Deployment и Pod с `Running`, `READY 1/1`.
Пока образ скачивается, возможен `ContainerCreating`.
Готовность без отдельной readiness-пробы ещё не доказывает работу HTTP;
ниже проверяем настоящий запрос.
`nginx:stable-alpine` — изменяемый тег, версия при повторении может отличаться.

## HTTP через туннель в одной вкладке

Чтобы не путаться в нескольких вкладках, запусти port-forward в фоне:

```zsh
kubectl --context kind-orderflow-study -n orderflow-study \
  port-forward deployment/hello 8081:80 > /tmp/orderflow-hello-port-forward.log 2>&1 &
hello_forward_pid=$!
```

Дождись появления `Forwarding from` в логе, затем выполни HTTP-запрос:

```zsh
cat /tmp/orderflow-hello-port-forward.log
curl -i 'http://localhost:8081'
```

Ожидается `200 OK` и `Welcome to nginx!`.
Порт 8081 принадлежит Mac, порт 80 — nginx в выбранном Pod.
Service для такого подключения не требуется.
Команда port-forward выбирает конкретный Pod Deployment; после его удаления
туннель может завершиться и не переключается автоматически на новый Pod.

Для остановки фонового туннеля в той же вкладке:

```zsh
kill "$hello_forward_pid"
```

Переменная хранит PID только в этой вкладке. Если вкладка другая или порт занят:

```zsh
lsof -nP -iTCP:8081 -sTCP:LISTEN
```

Сверь `COMMAND` и `PID`. Если порт занимает прежний kubectl port-forward,
останови именно этот процесс командой `kill` с фактическим PID, затем повтори
запуск туннеля. Числа из старого вывода не используй: PID может измениться.
Для неясного процесса сначала уточни его назначение.
`address already in use` означает занятый локальный порт, а не поломку Pod.

Если port-forward запущен без `&`, он занимает терминал до `Ctrl+C`.
Другие команды вводи только после возврата приглашения shell.
`Ctrl+C` останавливает такой туннель, но не Deployment и не Pod.

## Проверка замены Pod

Сначала останови свой туннель и посмотри текущее имя Pod:

```zsh
kubectl --context kind-orderflow-study -n orderflow-study get pods -l app=hello -o wide
```

В этом учебном Deployment один Pod. Получи его текущее имя и удали только его:

```zsh
hello_pod=$(kubectl --context kind-orderflow-study -n orderflow-study \
  get pods -l app=hello -o jsonpath='{.items[0].metadata.name}')
kubectl --context kind-orderflow-study -n orderflow-study delete pod "$hello_pod"
kubectl --context kind-orderflow-study -n orderflow-study get pods -l app=hello -o wide
```

Появится новый Pod с другим окончанием имени и небольшим возрастом.
При необходимости повтори `get pods`, пока не получишь `Running`, `READY 1/1`.
Deployment и ReplicaSet при этой проверке не удаляем.
Затем снова запусти фоновый port-forward из предыдущего раздела и повтори curl.

## События и логи

`get` показывает краткое состояние, `describe` — подробности и события,
`logs` — stdout/stderr контейнера. Для событий Deployment:

```zsh
kubectl --context kind-orderflow-study -n orderflow-study describe deployment hello
```

Для событий ReplicaSet выбери его по метке нашего Deployment:

```zsh
kubectl --context kind-orderflow-study -n orderflow-study describe replicasets -l app=hello
```

В разделе `Events` ожидаются `ScalingReplicaSet` у Deployment и
`SuccessfulCreate` у ReplicaSet. События хранятся ограниченное время;
при позднем повторении старых записей может уже не быть.

```zsh
kubectl --context kind-orderflow-study -n orderflow-study logs deployment/hello --tail=20
```

Логи нового Pod содержат его собственный запуск, а не запросы старого контейнера.
При `ImagePullBackOff` начни с `describe pod` и событий скачивания образа:
процесса приложения ещё может не быть. При `Pending` смотри события размещения
и доступные ресурсы, прежде чем менять настройки приложения.

## Проверенный результат

В ручной практике 19 декабря 2026 года получены:

- kind `v0.33.0` на `darwin/arm64`, kubectl `v1.36.1`.
- Узел `orderflow-study-control-plane`: `Ready`, Kubernetes `v1.37.0`.
- Namespace `orderflow-study`: `Active`.
- Deployment `hello`, ReplicaSet `hello-5dc48989fc`, один готовый Pod.
- nginx `1.30.9`: HTTP 200 и страница приветствия через localhost:8081.
- Удалён Pod `hello-5dc48989fc-jdfmp` с IP `10.244.0.5`;
  создан `hello-5dc48989fc-hlrzm` с IP `10.244.0.6`, `Running`, `READY 1/1`.
- События ReplicaSet содержали `SuccessfulCreate` для обоих Pod;
  логи замены подтвердили запуск nginx.
- После устранения занятого порта и восстановления туннеля повторно получен HTTP 200.

Имена, IP и версии — результаты конкретной проверки; при повторении они могут
отличаться. Digest образа nginx в этой проверке не фиксировался.
Кластер и namespace сохраняем для последующей работы; удалять их ради остановки
туннеля не нужно. Следующая проверенная конфигурация приложения и временной БД
описана в [инструкции развёртывания OrderFlow](kubernetes-deployment.md).

## Официальные инструкции

- [kind: установка и создание кластера](https://kind.sigs.k8s.io/docs/user/quick-start/)
- [kubectl port-forward](https://kubernetes.io/docs/reference/kubectl/generated/kubectl_port-forward/)
