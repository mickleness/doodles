#!/bin/bash
#
# Bundle Spare Parts: releases/spare-parts/<version>/Spare-Parts-<version>.jar
# This runs on any computer that has Java.
#
# This also puts the jar and a download page in spare-parts/. GitHub Pages serves that folder, so
# its address always has the latest release: https://mickleness.github.io/doodles/spare-parts/
#
# The version comes from VERSION in SparePartsApp.java.
#
# Usage: ./build-spare-parts.sh [--force]
#   --force   replace the jar if this version was already built

set -euo pipefail
cd "$(dirname "$0")"

SOURCES=src/main/java
RESOURCES=src/main/resources/com/pump
APP=$SOURCES/com/pump/spareparts/SparePartsApp.java
MAIN_CLASS=com.pump.spareparts.SparePartsApp
# the oldest version of Java that can run the jar
JAVA_RELEASE=21
# this is part of a permanent address, so don't rename it
LATEST=spare-parts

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

VERSION=$(sed -n 's/.*String VERSION = "\([^"]*\)".*/\1/p' "$APP")
[[ $VERSION =~ ^[0-9][0-9A-Za-z._-]*$ ]] || fail "couldn't read a valid VERSION from $APP"

JAR=releases/spare-parts/$VERSION/Spare-Parts-$VERSION.jar
if [[ -e $JAR && $FORCE == false ]]; then
	fail "$JAR already exists. Change VERSION in $APP, or use --force to replace it."
fi

# compile in an empty folder, so nothing left over from other builds is included
BUILD=$(mktemp -d)
trap 'rm -rf "$BUILD"' EXIT
CLASSES=$BUILD/classes/com/pump
mkdir -p "$CLASSES"/{spareparts,rollover,words}
# this finds the classes that the app uses, including the ones it shares with Rollover
javac --release $JAVA_RELEASE -encoding UTF-8 -d "$BUILD/classes" -sourcepath $SOURCES "$APP"
cp "$RESOURCES"/spareparts/* "$CLASSES/spareparts/"
cp "$RESOURCES"/rollover/{*.ttf,*-OFL.txt} "$CLASSES/rollover/"
cp "$RESOURCES"/words/*.txt "$CLASSES/words/"

printf 'Implementation-Title: Spare Parts\nImplementation-Version: %s\n' "$VERSION" > "$BUILD/manifest.txt"
jar --create --file "$BUILD/Spare-Parts.jar" --manifest "$BUILD/manifest.txt" --main-class $MAIN_CLASS \
	-C "$BUILD/classes" .

PAGE=$BUILD/page
mkdir -p "$PAGE"/{fonts,images}
sed "s/{{VERSION}}/$VERSION/" pages/spare-parts/index.html > "$PAGE/index.html"
cp "$BUILD/Spare-Parts.jar" "$RESOURCES/words/cmudict-LICENSE.txt" "$PAGE/"
cp "$RESOURCES"/rollover/{Blinker-Regular.ttf,ChangaOne-Regular.ttf,Blinker-OFL.txt,ChangaOne-OFL.txt} "$PAGE/fonts/"
cp "$RESOURCES/spareparts/icon.png" "$PAGE/images/"
for SIZE in 64 180; do
	sips -z $SIZE $SIZE "$RESOURCES/spareparts/dock-icon.png" --out "$PAGE/images/icon-$SIZE.png" > /dev/null
done

# only replace existing files once everything has worked
mkdir -p "$(dirname "$JAR")"
mv -f "$BUILD/Spare-Parts.jar" "$JAR"
rm -rf "$LATEST"
mv "$PAGE" "$LATEST"
echo "Built $JAR, and updated $LATEST/"
