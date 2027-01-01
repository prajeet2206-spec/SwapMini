#!/bin/bash
set -eu
cd "$(dirname "$0")/.."
TEMP=$(mktemp -d)
trap 'rm -rf "$TEMP"' EXIT
if [ -z "${JSON_JAR:-}" ]; then
  JSON_JAR="$TEMP/json.jar"
  curl -fsSL https://repo.maven.apache.org/maven2/org/json/json/20240303/json-20240303.jar -o "$JSON_JAR"
fi
java -m jdk.compiler/com.sun.tools.javac.Main -encoding UTF-8 -cp "$JSON_JAR" -d "$TEMP" app/src/main/java/in/swapmini/prints/{Plan,PrinterLink,Report}.java tests/{Check,TransportTest}.java
java -cp "$TEMP:$JSON_JAR" in.swapmini.prints.Check
cd "$TEMP"
keytool -genkeypair -keystore ca.p12 -alias root -dname "CN=Loopback" -storepass test-only -keyalg EC -ext bc:c -validity 1
keytool -exportcert -keystore ca.p12 -alias root -storepass test-only -rfc -file ca.pem
keytool -genkeypair -keystore device.p12 -alias local -dname "CN=ABC123456789012" -storepass test-only -keyalg EC -validity 1
keytool -certreq -keystore device.p12 -alias local -storepass test-only -file server.req
keytool -gencert -keystore ca.p12 -alias root -storepass test-only -infile server.req -outfile server.cer -validity 1 -ext eku=serverAuth
keytool -importcert -noprompt -keystore device.p12 -alias ca -storepass test-only -file ca.pem
keytool -importcert -noprompt -keystore device.p12 -alias local -storepass test-only -file server.cer
java -cp "$TEMP" in.swapmini.prints.TransportTest device.p12 ca.pem
