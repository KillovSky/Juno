#!/bin/sh
# Compila para out/juno.jar. Requer apenas o JDK 21.
set -e
cd "$(dirname "$0")"
rm -rf out
javac -Xlint:all -encoding UTF-8 -d out/classes $(find src -name '*.java')
jar --create --file out/juno.jar --main-class juno.Main -C out/classes .
