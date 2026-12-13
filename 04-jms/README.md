# №4. JMS

При добавлении, изменении или удалении записи оба MDB получают событие из JMS Topic. Один пишет его в `catalog_audit`. Второй отправляет письмо, когда остаток сорта опускается ниже пяти пачек.


1. Использовать `coffee_catalog` и `jdbc/CoffeeCatalog` из первой работы. Выполнить `psql -h localhost -U coffee_app -d coffee_catalog -f db/audit.sql`.
2. В [консоли GlassFish](http://localhost:4848) создать `jms/CoffeeCatalogConnectionFactory` типа `jakarta.jms.ConnectionFactory` и `jms/CoffeeCatalogChanges` типа `jakarta.jms.Topic`. Физическое имя Topic - `CoffeeCatalogChanges`.
3. Запустить [Mailpit](https://mailpit.axllent.org/docs/install/) командой `mailpit.exe --smtp 127.0.0.1:1025 --listen 127.0.0.1:8025`. В Jakarta Mail Sessions создать `mail/CoffeeCatalog` с хостом `127.0.0.1`, пользователем `coffee`, отправителем `coffee@catalog.test` и протоколом `smtp`. Задать `mail-smtp-port=1025`, `mail-smtp-auth=false`, `mail-smtp-starttls-enable=false` и `mail-coffee-recipient=alerts@catalog.test`.
4. Выполнить `mvn clean package`. Через Applications / Deploy загрузить `target/coffee-catalog-jms.war` с контекстом `coffee-catalog-jms`. Открыть [каталог](http://localhost:8080/coffee-catalog-jms/).




![Письмо о низком остатке в Mailpit](screenshots/mailpit.png)

![Записи о тестовом сорте в PostgreSQL](screenshots/audit.png)
