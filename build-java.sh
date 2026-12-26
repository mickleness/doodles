#!/bin/bash
#
# Bundle the Java version of Rollover: releases/<version>/Rollover-<version>.jar
# This runs on any computer that has Java.
#
# The version comes from VERSION in RolloverApp.java.
#
# Usage: ./build-java.sh [--force]
#   --force   replace the jar if this version was already built

set -euo pipefail
cd "$(dirname "$0")"

PACKAGE=com/pump/rollover
SOURCES=src/main/java/$PACKAGE
RESOURCES=src/main/resources/$PACKAGE
WORDS=com/pump/words
MAIN_CLASS=com.pump.rollover.RolloverApp
# the oldest version of Java that can run the jar
JAVA_RELEASE=21

fail() {
	echo "error: $1" >&2
	exit 1
}

FORCE=false
case "${1:-}" in
	"") ;;
	--force) FORCE=true ;;
	*) fail "unknown option: $1 (usage: $0 [--force])" ;;
esac

VERSION=$(sed -n 's/.*String VERSION = "\([^"]*\)".*/\1/p' "$SOURCES/RolloverApp.java")
[[ $VERSION =~ ^[0-9A-Za-z][0-9A-Za-z._-]*$ ]] || fail "couldn't read a valid VERSION from RolloverApp.java"

JAR=releases/$VERSION/Rollover-$VERSION.jar
if [[ -e $JAR && $FORCE == false ]]; then
	fail "$JAR already exists. Change VERSION in RolloverApp.java, or use --force to replace it."
fi

# compile in an empty folder, so nothing left over from other builds is included
BUILD=$(mktemp -d)
trap 'rm -rf "$BUILD"' EXIT
mkdir "$BUILD/classes"
javac --release $JAVA_RELEASE -encoding UTF-8 -d "$BUILD/classes" "$SOURCES"/*.java \
	src/main/java/$WORDS/WordList.java
cp -R "$RESOURCES"/. "$BUILD/classes/$PACKAGE/"
mkdir -p "$BUILD/classes/$WORDS"
cp src/main/resources/$WORDS/{answers,enable1_5_letter_words}.txt "$BUILD/classes/$WORDS/"
find "$BUILD/classes" -name .DS_Store -delete

printf 'Implementation-Title: Rollover\nImplementation-Version: %s\n' "$VERSION" > "$BUILD/manifest.txt"
jar --create --file "$BUILD/Rollover.jar" --manifest "$BUILD/manifest.txt" --main-class $MAIN_CLASS \
	-C "$BUILD/classes" .

# only replace an existing jar once everything has worked
mkdir -p "$(dirname "$JAR")"
mv -f "$BUILD/Rollover.jar" "$JAR"
echo "Built $JAR"
