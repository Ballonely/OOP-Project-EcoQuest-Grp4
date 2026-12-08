#!/usr/bin/env bash
set -euo pipefail

cd "$(dirname "$0")/.."
mkdir -p .web-build/classes web

JAR=.web-build/jlayer-1.0.1.jar
if [ ! -f "$JAR" ]; then
  curl --fail --location --silent --show-error \
    https://repo.maven.apache.org/maven2/javazoom/jlayer/1.0.1/jlayer-1.0.1.jar \
    --output "$JAR"
fi
echo "2bfef7a5a4c9af2184ff74b460b6d7d24349b98a  $JAR" | sha1sum --check --status

find src -name '*.java' -print0 | xargs -0 javac --release 17 -encoding UTF-8 \
  -cp "$JAR" -d .web-build/classes
cp -R assets data .web-build/classes/

# Include the MP3 decoder so CheerpJ only needs to fetch one application JAR.
(cd .web-build/classes && jar xf ../jlayer-1.0.1.jar)
rm -f .web-build/classes/META-INF/MANIFEST.MF
jar --create --file web/ecoquest.jar --main-class com.ecoquest.Main \
  -C .web-build/classes .

# The desktop code also opens some art and map data as ordinary files.
cp -R assets data web/
