#!/bin/bash
#
# Build Spare Parts, in releases/spare-parts/<version>/:
#   Spare-Parts-<version>.jar      runs on any computer that has Java
#   web/                           the web version. Put its contents on any web host, or open index.html
#   Spare-Parts-<version>-web.zip  the web version, for uploading to itch.io
#
# This also copies the web version and the jar to spare-parts/. GitHub Pages serves that folder, so
# its address always has the latest release: https://mickleness.github.io/doodles/spare-parts/
#
# The two versions share their word lists, puzzles, fonts and pictures. The web version's rules are
# in web/spare-parts/game.js, which has to match the Java version's.
#
# The version comes from VERSION in SparePartsApp.java.
#
# Usage: ./build-spare-parts.sh [--force]
#   --force   replace the files if this version was already built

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

RELEASE=releases/spare-parts/$VERSION
if [[ -e $RELEASE && $FORCE == false ]]; then
	fail "$RELEASE already exists. Change VERSION in $APP, or use --force to replace it."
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

WEB=$BUILD/web
mkdir -p "$WEB"/{fonts,images}
cp web/theme.js web/spare-parts/*.js web/spare-parts/*.css "$RESOURCES/words/cmudict-LICENSE.txt" "$WEB/"
sed "s/{{VERSION}}/$VERSION/" web/spare-parts/index.html > "$WEB/index.html"

# Write a list, without its comments, as JavaScript. A page that isn't on a web host can't read text files.
write_words() {
	printf "const %s = '%s'.split(' ');\n" "$1" "$(grep -v '^#' "$RESOURCES/words/$2" | tr -s '[:space:]' ' ' | tr '[:lower:]' '[:upper:]' | sed 's/^ //; s/ $//')"
}
write_puzzles() {
	printf "\t%s: '%s'.split(';'),\n" "$1" "$(grep -v '^#' "$RESOURCES/spareparts/$2" | tr '\n' ';' | sed 's/;$//')"
}
{
	echo "// build-spare-parts.sh makes this file from $RESOURCES"
	write_words ANSWERS answers.txt
	write_words GUESSES enable1_5_letter_words.txt
	echo "const PUZZLES = {"
	write_puzzles easy puzzles.txt
	write_puzzles medium puzzles-2.txt
	write_puzzles challenge puzzles-3.txt
	echo "};"
} > "$WEB/words.js"

cp "$RESOURCES"/rollover/{Blinker-Regular.ttf,Blinker-Bold.ttf,ChangaOne-Regular.ttf,Blinker-OFL.txt,ChangaOne-OFL.txt} "$WEB/fonts/"
cp "$RESOURCES/spareparts/icon.png" "$WEB/images/"
for SIZE in 64 180; do
	sips -z $SIZE $SIZE "$RESOURCES/spareparts/dock-icon.png" --out "$WEB/images/icon-$SIZE.png" > /dev/null
done
# index.html has to be at the top of the zip
(cd "$WEB" && zip -qrX ../web.zip .)

# only replace existing files once everything has worked
rm -rf "$RELEASE" "$LATEST"
mkdir -p "$RELEASE"
mv "$WEB" "$RELEASE/web"
mv "$BUILD/web.zip" "$RELEASE/Spare-Parts-$VERSION-web.zip"
mv "$BUILD/Spare-Parts.jar" "$RELEASE/Spare-Parts-$VERSION.jar"
cp -R "$RELEASE/web" "$LATEST"
cp "$RELEASE/Spare-Parts-$VERSION.jar" "$LATEST/Spare-Parts.jar"
echo "Built $RELEASE, and updated $LATEST/"
