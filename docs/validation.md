# Валидация и ответы об ошибках

## Что реализовано

Добавлен spring-boot-starter-validation. POST товара, PUT цены и POST заказа принимают DTO с @Valid.

| DTO и поле | Правила |
|---|---|
| CreateProductRequest.id | @Positive |
| CreateProductRequest.name | @NotBlank |
| CreateProductRequest.amount | @PositiveOrZero |
| CreateProductRequest.price | @NotNull, @DecimalMin("0.00"), @Digits(integer=10, fraction=2) |
| UpdateProductRequest.price | Такие же правила цены |
| CreateOrderItemRequest.productId, quantity | @Positive |
| CreateOrderRequest.items | @NotEmpty; @Valid проверяет DTO позиций; @NotNull на элементе запрещает null внутри списка |

Примитивные id/quantity при отсутствии в JSON равны 0 и отклоняются. Отсутствующий amount равен 0 и допускается. Проверка наличия товара в БД выполняется сервисом, а не Bean Validation. Проверки сервиса и конструктора позиции сохранены.

## Общий формат

ApiError содержит status, message и Map<String, String> errors. ApiExceptionHandler с @RestControllerAdvice обрабатывает:

| Исключение | Статус | Ответ |
|---|---:|---|
| MethodArgumentNotValidException | 400 | «Некорректные данные», сообщения по полям |
| HttpMessageNotReadableException | 400 | «Не удалось прочитать JSON запроса», errors пуст |
| MethodArgumentTypeMismatchException | 400 | «Некорректный параметр запроса», имя параметра и ожидаемый тип |
| IllegalArgumentException | 400 | Контролируемое сообщение приложения |
| ResourceNotFoundException | 404 | «Товар не найден» или «Заказ не найден» |
| ResourceConflictException | 409 | «Товар с таким id уже существует» |

Локальный текстовый обработчик OrderController удалён. GET/PUT/DELETE отсутствующего товара, GET отсутствующего заказа и повторный id товара используют общий обработчик. Неправильный диапазон пагинации также передаётся в него.

**Изменение контракта:** отсутствующий товар при POST /orders теперь возвращает 404 вместо исторического 400. Исключение остаётся RuntimeException, поэтому откат транзакции сохраняется. Пустые тела 404/409 заменены JSON.

## Проверки, выполненные Глебом через API

| Сценарий | Результат |
|---|---|
| Название из пробелов | 400, errors.name |
| Отрицательная цена | 400 |
| Пустое название, id=0, amount=-1, цена не передана | 400, четыре поля: name, id, amount, price |
| POST и PUT с price=1.001 | Оба 400, errors.price |
| Пустой список позиций | 400 |
| quantity=0 внутри позиции | 400 |
| items=[null] | 400 с ошибкой элемента списка |
| Повреждённый JSON без закрывающей скобки | 400, общий JSON без технической причины |
| GET /products/999999 | 404, общий JSON |
| Повторный POST товара 401 | 409, общий JSON |
| page=-1 и page=abc | Оба 400, общий JSON; для abc указано поле page |
| POST товара 402, amount=1, price=0.00 | 201 |
| Заказ товара 402, quantity=1 | 201, id=12 |
| GET /orders/12 | 200, quantity=1, unitPrice=0.00, total=0.00 |
| Ошибка отсутствующего товара после первой правильной позиции | 404, исходные количества заказов и позиций совпали после операции |

Последняя проверка отката сопровождалась отдельным SQL в pgAdmin. Числа относятся к конкретному состоянию учебной БД и не являются постоянным условием повторения.

## Повторная проверка

Запусти приложение по README. Невалидные запросы ниже не должны создавать товар. Если нужен успешный сценарий, выбери свободный положительный id, чтобы он не конфликтовал с имеющимися товарами.

```zsh
curl -i -X POST http://localhost:8080/products -H 'Content-Type: application/json' -d '{"id":0,"name":"","amount":-1}'
curl -i -X POST http://localhost:8080/products -H 'Content-Type: application/json' -d '{"id":402,"name":"Чай","amount":1,"price":1.001}'
curl -i -X PUT http://localhost:8080/products/401 -H 'Content-Type: application/json' -d '{"price":1.001}'
curl -i -X POST http://localhost:8080/orders -H 'Content-Type: application/json' -d '{"items":[]}'
curl -i -X POST http://localhost:8080/orders -H 'Content-Type: application/json' -d '{"items":[null]}'
curl -i -X POST http://localhost:8080/orders -H 'Content-Type: application/json' -d '{"items":[{"productId":402,"quantity":0}]}'
curl -i -X POST http://localhost:8080/products -H 'Content-Type: application/json' -d '{"id":402,"name":"Чай","amount":1,"price":100.00'
curl -i 'http://localhost:8080/products?page=-1&size=5'
curl -i 'http://localhost:8080/products?page=abc&size=5'
curl -i http://localhost:8080/products/999999
curl -i http://localhost:8080/orders/999999
curl -i -X PUT http://localhost:8080/products/999999 -H 'Content-Type: application/json' -d '{"price":10.00}'
curl -i -X DELETE http://localhost:8080/products/999999
```

Первые девять команд — 400; последние четыре — 404, если ресурс с id 999999 отсутствует. Во всех ответах ожидаются status, message и errors.

Для проверки rollback запомни исходные числа в pgAdmin для orderflow_web:

```sql
SELECT
    (SELECT COUNT(*) FROM public.orders) AS orders_count,
    (SELECT COUNT(*) FROM public.order_items) AS items_count;
```

Затем отправь заказ: первый productId должен существовать, второй — отсутствовать. При сохранении набора занятия подходят 402 и 999999.

```zsh
curl -i -X POST http://localhost:8080/orders -H 'Content-Type: application/json' -d '{"items":[{"productId":402,"quantity":1},{"productId":999999,"quantity":1}]}'
```

После ответа 404 повтори SQL: числа должны совпасть. Проверка валидации количества 0 сама по себе больше не доказывает транзакционный rollback: @Valid отклоняет запрос до входа в сервис.

## Проверки и ограничения

Ручные HTTP/SQL-проверки приведены выше. Существующие unit-тесты модели/сервиса и contextLoads запускаются через mvn test; отдельные автоматические HTTP/DB-тесты описаны в [документации тестирования](testing.md). Наличие аннотации в коде не означает, что каждая возможная комбинация отдельно проверена вручную.

Общий обработчик не раскрывает техническую причину чтения JSON и не добавляет стек в ApiError. Универсальный обработчик всех неожиданных ошибок пока не добавлен. Удаление товара с существующими позициями заказа ещё не имеет отдельного согласованного ответа. Map хранит одно сообщение на поле; при нескольких нарушениях одного поля остаётся одно из сообщений.

## Итоговая проверка сборки

После реализации валидации выполнен mvn test: 21 тест, 0 ошибок, 0 падений, 0 пропусков. Включены 6 тестов Product, 14 CatalogService и проверка запуска Spring с PostgreSQL. Новые обработчики и DTO дополнительно проверены ручными сценариями выше.
