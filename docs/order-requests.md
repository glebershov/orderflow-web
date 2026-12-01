# День 22 — заказы и транзакции

Приложение: http://localhost:8080. База: orderflow_web, миграции V1 и V2.
Команды curl выполняй в отдельном терминале, SQL — в pgAdmin для orderflow_web.
Исходные товары: чай №10 по 100.00, кофе №20 по 250.00. Перед повторением подготовь эти товары и цены через API, сохраняя существующие данные.

## Создать заказ

```bash
curl -i -X POST http://localhost:8080/orders -H 'Content-Type: application/json' -d '{"items":[{"productId":10,"quantity":2},{"productId":20,"quantity":1}]}'
```

Ожидается 201 и id заказа. В выполненной практике id равен 1. При повторении замени 1 далее на id из ответа. Цену берёт сервис из БД.

## Прочитать заказ

```bash
curl -i http://localhost:8080/orders/1
curl -i http://localhost:8080/orders/999999
```

Первый запрос: 200, две позиции, total 450.00. Второй: 404 без тела, если заказа нет. Порядок позиций не гарантирован.

```sql
SELECT o.id AS order_id, p.name, oi.quantity, oi.unit_price,
       oi.quantity * oi.unit_price AS line_total
FROM orders o
JOIN order_items oi ON oi.order_id = o.id
JOIN products p ON p.id = oi.product_id
WHERE o.id = 1;
```

Ожидается: чай 2 × 100.00 = 200.00; кофе 1 × 250.00 = 250.00.

## Сохранение цены покупки

```bash
curl -i -X PUT http://localhost:8080/products/10 -H 'Content-Type: application/json' -d '{"price":200.00}'
```

Ожидается 204. Повтори GET заказа и SQL выше: unit_price чая остаётся 100.00, сумма заказа 450.00.

## Проверка отката

Запомни количество строк до ошибочного запроса:

```sql
SELECT
    (SELECT COUNT(*) FROM orders) AS orders_count,
    (SELECT COUNT(*) FROM order_items) AS items_count;
```

В выполненном сценарии было 1 и 2. При повторении исходные числа могут отличаться. После каждой ошибки сравни их с исходными, не создавая параллельно другие заказы.

### Отсутствующий товар во второй позиции

Товара №999 не должно быть в каталоге.

```bash
curl -i -X POST http://localhost:8080/orders -H 'Content-Type: application/json' -d '{"items":[{"productId":10,"quantity":1},{"productId":999,"quantity":1}]}'
```

Ожидается 400 и текст «Товар не найден». После завершения запроса повтори SQL подсчёта: числа не изменились.

### Нулевое количество во второй позиции

```bash
curl -i -X POST http://localhost:8080/orders -H 'Content-Type: application/json' -d '{"items":[{"productId":10,"quantity":1},{"productId":20,"quantity":0}]}'
```

Ожидается 400 и текст «Количество должно быть больше нуля». После завершения запроса повтори SQL подсчёта: числа не изменились.

## Подтверждённый результат

Создание — 201, GET — 200, неизвестный заказ — 404. Цена покупки не меняется вслед за каталогом. Обе ошибки второй позиции дают 400, в БД осталось 1 заказ и 2 позиции.

Исключение выходит из createOrder(), Spring откатывает транзакцию, затем контроллер возвращает 400. Сам HTTP-статус откат не вызывает. Пропуски автоматически выданных id после отката допустимы.
