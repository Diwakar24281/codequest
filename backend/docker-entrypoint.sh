#!/bin/sh
set -e

# Convert a mounted PEM CA certificate (e.g. TiDB Cloud CA via Render Secret Files)
# into a PKCS12 truststore compatible with Java 17 KeyStore & mysql-connector-j 8.3.0.
if [ -n "${DB_CA_CERT_PATH:-}" ] && [ -f "$DB_CA_CERT_PATH" ]; then
  rm -f /tmp/tidb-truststore.p12
  keytool -importcert -noprompt -trustcacerts -alias tidb-ca \
    -file "$DB_CA_CERT_PATH" \
    -keystore /tmp/tidb-truststore.p12 \
    -storetype PKCS12 \
    -storepass changeit >/dev/null
  export DB_JDBC_EXTRA_PARAMS="${DB_JDBC_EXTRA_PARAMS:-}&trustCertificateKeyStoreUrl=file:/tmp/tidb-truststore.p12&trustCertificateKeyStoreType=PKCS12&trustCertificateKeyStorePassword=changeit"
fi

exec java -Xms128m -Xmx288m -XX:MaxMetaspaceSize=112m -XX:+UseSerialGC -jar /app/app.jar
