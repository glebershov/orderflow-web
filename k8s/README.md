# Манифесты OrderFlow

Context: `kind-orderflow-study`, namespace: `orderflow-study`.

- `app-config.yaml` — ConfigMap с обычными настройками.
- `app.yaml` — Deployment и Service приложения; требует ConfigMap и Secret.
- `app-probes-patch.yaml` — strategic merge patch трёх проб и ресурсов контейнера `app`.
- `pvc.yaml` — PVC `orderflow-db-data`, 1Gi, ReadWriteOnce.
- `db-pvc-patch.yaml` — patch подключения PVC к существующему Deployment `db`.
- `db-ephemeral.yaml` — первоначальная временная БД с emptyDir; после перехода
  на PVC повторно не применять.

**Не используй `kubectl apply -f k8s/` для всего каталога:** здесь есть patch
и прежний временный вариант БД. Patch выполняется через `kubectl patch`,
а не `apply`. Возврат на emptyDir может привести к потере текущих данных
при последующем жизненном цикле Pod.

Порядок действий и проверенные результаты:

- [Первоначальное развёртывание](../docs/kubernetes-deployment.md).
- [ConfigMap, переход на PVC и работа с текущим стендом](../docs/kubernetes-storage.md).
- [Пробы, ресурсы, реплики и откат](../docs/kubernetes-probes.md).

`app.yaml` фиксирует две реплики и образ `orderflow:v3`. Пробы и ресурсы
хранятся отдельно: на свежем стенде после `app.yaml` обязательно примени
`app-probes-patch.yaml` через `kubectl patch --type=strategic --patch-file`,
как описано в инструкции. Сам по себе `app.yaml` этих настроек не содержит.

Рабочие пароли не храним в манифестах. `.env.k8s.local` остаётся локальным;
не выгружай содержимое Secret в Git или чат. Существующий PVC и Secret
не удаляются ради повторения инструкции.
