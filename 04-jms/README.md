# №4. JMS

Каталог обжарщиков и сортов кофе публикует изменения в JMS Topic. Один обработчик записывает события в таблицу `catalog_audit` в PostgreSQL, второй отправляет письмо, когда остаток сорта опускается ниже пяти пачек.

## Запуск в Docker

Из корня репозитория выполните две команды.

```sh
cd 04-jms
docker compose up --build --wait
```

- [Каталог](http://127.0.0.1:8083/coffee-catalog-jms/)
- [Mailpit](http://127.0.0.1:8025/)
- [Консоль GlassFish](https://127.0.0.1:4850/)


![Письмо о низком остатке в Mailpit](screenshots/mailpit.png)

![Записи о тестовом сорте в PostgreSQL](screenshots/audit.png)
