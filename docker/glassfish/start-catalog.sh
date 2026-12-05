#!/bin/sh
set -eu

domains=/opt/catalog/domains

# Обычный перезапуск сохраняет настройки домена и ручное развёртывание.
if [ ! -f "$domains/.configured" ]; then
    # Повторить настройку с чистым доменом после прерванного первого запуска.
    if [ -f "$domains/catalog/config/domain.xml" ]; then
        asadmin delete-domain --domaindir "$domains" catalog
    fi

    password_file=$(mktemp)
    trap 'rm -f "$password_file"' EXIT

    escape_password() {
        printf '%s' "$1" | sed -e 's/\\/\\\\/g' -e 's/ /\\ /g'
    }

    admin() {
        asadmin --interactive=false --user admin --passwordfile "$password_file" "$@"
    }

    {
        printf 'AS_ADMIN_PASSWORD=%s\n' "$(escape_password "$GLASSFISH_ADMIN_PASSWORD")"
        printf 'AS_ADMIN_ALIASPASSWORD=%s\n' "$(escape_password "$COFFEE_DB_PASSWORD")"
    } > "$password_file"

    admin create-domain --domaindir "$domains" --adminport 4848 --instanceport 8080 catalog
    cp /opt/catalog/postgresql.jar "$domains/catalog/lib/"
    admin start-domain --domaindir "$domains" catalog
    admin create-password-alias coffee-db
    admin create-jdbc-connection-pool \
        --datasourceclassname org.postgresql.ds.PGSimpleDataSource \
        --restype javax.sql.DataSource \
        --property 'serverName=postgres:portNumber=5432:databaseName=coffee_catalog:user=coffee_app' \
        CoffeeCatalogPool
    admin set 'resources.jdbc-connection-pool.CoffeeCatalogPool.property.password=${ALIAS=coffee-db}'
    admin create-jdbc-resource --connectionpoolid CoffeeCatalogPool jdbc/CoffeeCatalog
    admin ping-connection-pool CoffeeCatalogPool

    if [ "$APP_CONTEXT" = coffee-catalog-jms ]; then
        admin create-jms-resource --restype jakarta.jms.ConnectionFactory jms/CoffeeCatalogConnectionFactory
        admin create-jms-resource --restype jakarta.jms.Topic \
            --property Name=CoffeeCatalogChanges jms/CoffeeCatalogChanges
        admin create-mail-resource --mailhost mailpit --mailuser coffee \
            --fromaddress coffee@catalog.test --transprotocol smtp \
            --property 'mail-smtp-port=1025:mail-smtp-auth=false:mail-smtp-starttls-enable=false:mail-coffee-recipient=alerts@catalog.test' \
            mail/CoffeeCatalog
    fi

    if [ "$AUTO_DEPLOY" = true ]; then
        admin deploy --name "$APP_CONTEXT" --contextroot "$APP_CONTEXT" /opt/catalog/app.war
    fi
    admin enable-secure-admin
    admin stop-domain --domaindir "$domains" catalog
    touch "$domains/.configured"
    rm -f "$password_file"
    trap - EXIT
fi

exec asadmin start-domain --verbose --domaindir "$domains" catalog
