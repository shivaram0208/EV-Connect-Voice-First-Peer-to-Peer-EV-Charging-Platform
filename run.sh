#!/usr/bin/env bash
set -e
cd "$(dirname "$0")"
command -v javac >/dev/null || { echo "A JDK (17 or newer) is required: https://adoptium.net"; exit 1; }
if command -v mvn >/dev/null; then
  MVN=mvn
else
  MVN=.tools/apache-maven-3.9.9/bin/mvn
  if [ ! -x "$MVN" ]; then
    echo "Maven not found. Downloading it once (about 9 MB)..."
    mkdir -p .tools
    curl -fL https://archive.apache.org/dist/maven/maven-3/3.9.9/binaries/apache-maven-3.9.9-bin.tar.gz | tar xz -C .tools
  fi
fi
echo 'Starting EV Connect. When you see "Started EvConnectApplication", open http://localhost:8080'
"$MVN" spring-boot:run
