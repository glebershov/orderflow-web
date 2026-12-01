# День 23 — пагинация, N+1 и план SQL

## Пагинация

GET /products принимает page (по умолчанию 0) и size (по умолчанию 5). Размер от 1 до 100; page < 0, size 0 и size 101 возвращают 400. Порядок фиксирован по id. Ответ упакован в Spring Data PagedModel: content и page.

Фактическая проверка на 12 товарах: страница 0 — id 10,20,101,102,103; страница 1 — 104–108; страница 2 — 109,110. Получены 5/5/2, без пересечений. После занятия каталог пополнялся: это исторический результат, не текущий размер каталога.

SQL страницы содержит ORDER BY id, OFFSET и FETCH FIRST. Page может выполнять дополнительный COUNT для totalElements; это не N+1. Первичный ключ по id может поддержать порядок выдачи; конкретный способ выбирает планировщик.

## Измерение N+1

Сценарий: GET /orders/6/product-names, три разные позиции с product_id 101,102,103. Оба замера сделаны после перезапуска сервера одним HTTP-запросом, в новом контексте загрузки Hibernate.

До исправления: 1 SELECT order_items по order_id и 3 SELECT products по id. Итого 4 SQL-запроса.

После: OrderItemRepository.findWithProductsByOrderId использует JPQL:

```java
select item
from OrderItem item
join fetch item.product
where item.order.id = :orderId
```

Метод getProductNames переключён на этот запрос. Получен один SELECT с JOIN order_items/products, без отдельных запросов товаров. Результат чтения тот же: какао, цикорий, кофе без кофеина. Обе ManyToOne настроены LAZY; чтение имён выполняется внутри @Transactional(readOnly = true).

## EXPLAIN на отдельном наборе

Схема day23_lab отделена от рабочих таблиц public. Она создавалась до применения V3, поэтому начальная копия order_items не имела индекса order_id.

```sql
CREATE SCHEMA day23_lab;
CREATE TABLE day23_lab.products (LIKE public.products INCLUDING ALL);
CREATE TABLE day23_lab.order_items (LIKE public.order_items INCLUDING ALL);

INSERT INTO day23_lab.products (id, name, amount, price)
SELECT n, 'Товар ' || n, 100, 50.00 + n * 0.10
FROM generate_series(1, 1000) AS numbers(n);

INSERT INTO day23_lab.order_items
    (id, order_id, product_id, quantity, unit_price)
SELECT n, (n - 1) / 10 + 1, p.id, 2, p.price
FROM generate_series(1, 100000) AS numbers(n)
JOIN day23_lab.products p ON p.id = (n - 1) % 1000 + 1;

ANALYZE day23_lab.products;
ANALYZE day23_lab.order_items;
```

Это команды первоначальной подготовки, не повторяй их поверх существующих таблиц. При новой лабораторной используй другую свободную схему. LIKE INCLUDING ALL копирует структуру и индексы, но не строки и не внешние ключи. После V3 новая копия может уже содержать индекс order_id — проверь pg_indexes, прежде чем сравнивать планы.

Реальный SELECT приложения после join fetch перенесён на лабораторные таблицы с конкретным номером вместо параметра:

```sql
EXPLAIN (ANALYZE, BUFFERS)
SELECT oi.id, oi.order_id, oi.product_id,
       p.id, p.amount, p.name, p.price,
       oi.quantity, oi.unit_price
FROM day23_lab.order_items oi
JOIN day23_lab.products p ON p.id = oi.product_id
WHERE oi.order_id = 5000;
```

Затем только в лабораторной схеме создан индекс:

```sql
CREATE INDEX order_items_order_id_idx
ON day23_lab.order_items (order_id);
ANALYZE day23_lab.order_items;
```

Повторён тот же EXPLAIN.

| Показатель | До | После |
|---|---|---|
| Поиск позиций | Seq Scan | Index Scan order_items_order_id_idx |
| Фильтр | order_id = 5000, отброшено 99990 строк | Index Cond: order_id = 5000 |
| Результат | 10 строк | 10 строк |
| Соединение | Nested Loop, поиск товаров через products_pkey | Hash Join, чтение 1000 товаров и построение хеш-таблицы |
| Буферы выполнения верхнего узла | shared hit=864 | shared hit=13 read=2 |
| Execution Time | 5.567 ms | 0.326 ms |

Это зафиксированные измерения из планов, присланных Глебом. Время зависит от кешей и окружения; сравнение не гарантирует постоянного ускорения. Буферы верхнего узла уже включают дочерние — их не нужно складывать повторно. Read означает чтение страницы в буфер PostgreSQL и не обязательно физический доступ к накопителю.

Запрос не содержит ORDER BY: отдельной сортировки в этих планах нет. Nested Loop — алгоритм соединения внутри одного SQL, не N+1 приложения. Индекс первичного ключа order_items.id не заменяет индекс по другому полю order_id.

## Перенос в приложение и проверка поведения

V3__add_order_items_order_id_index.sql создала индекс по public.order_items(order_id). Flyway подтвердил применение версии 3.

После изменений создан заказ №7: две единицы товара 101 по 180.00 и одна товара 102 по 160.00. GET вернул 520.00. При отсутствующем товаре во второй позиции API вернул 400; отдельный SQL до и после показал 3 заказа и 7 позиций — частичный заказ не сохранился.

Код новых автоматических HTTP/DB-тестов в этот день не добавлялся. Результаты подтверждены ручными запросами, SQL и журналами приложения.
