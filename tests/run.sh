#!/usr/bin/env bash
set -euo pipefail
python3 -m unittest discover -s tests
mkdir -p out/test
json=${JSON_JAR:-tools/json-20240303.jar}
cp="jsoup.jar:$json"
if command -v javac >/dev/null; then
 javac -encoding UTF-8 -cp "$cp" -d out/test Competitions.java RecentLive.java LiveScan.java LiveGate.java Catalog.java BeinHealth.java LiveBalance.java LiveWindow.java FixtureFeeds.java Directory.java Scout.java NetworkPolicy.java LiveResults.java ScoreBoard.java TeamNames.java MatchNames.java Kickoff.java TeamIndex.java StationId.java CastRelay.java StreamOptions.java Feeds.java tests/Checks.java tests/NamesCheck.java
else
 java -jar /tmp/sdk/ecj.jar -8 -proc:none -nowarn -classpath "$cp" -d out/test Competitions.java RecentLive.java LiveScan.java LiveGate.java Catalog.java BeinHealth.java LiveBalance.java LiveWindow.java FixtureFeeds.java Directory.java Scout.java NetworkPolicy.java LiveResults.java ScoreBoard.java TeamNames.java MatchNames.java Kickoff.java TeamIndex.java StationId.java CastRelay.java StreamOptions.java Feeds.java tests/Checks.java tests/NamesCheck.java
fi
java -cp "out/test:$cp" app.dalgatv.izle.Checks
