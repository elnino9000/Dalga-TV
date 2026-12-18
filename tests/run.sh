#!/usr/bin/env bash
set -euo pipefail
python3 -m unittest discover -s tests
mkdir -p out/test
json=${JSON_JAR:-out/json.jar}
if [[ ! -s "$json" ]]; then curl -fsSL https://repo.maven.apache.org/maven2/org/json/json/20240303/json-20240303.jar -o "$json"; fi
cp="jsoup.jar:$json"
if command -v javac >/dev/null; then
 javac -encoding UTF-8 -cp "$cp" -d out/test Catalog.java Directory.java Scout.java Feeds.java tests/Checks.java
else
 java -jar /tmp/sdk/ecj.jar -8 -proc:none -nowarn -classpath "$cp" -d out/test Catalog.java Directory.java Scout.java Feeds.java tests/Checks.java
fi
java -cp "out/test:$cp" app.dalgatv.izle.Checks
