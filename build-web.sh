#!/bin/bash
#
# Build the web version of Rollover: releases/<version>/web/ and
# releases/<version>/Rollover-<version>-web.zip
#
# This also copies the web version to rollover/. GitHub Pages serves that folder, so its address
# always has the latest release: https://mickleness.github.io/doodles/rollover/
#
# Put the contents of the folder on any web host, or upload the zip to itch.io. It also
# works without a host: open index.html. It never contacts another site,
# but it has a link to the home page, which lists the other games.
#
# It shares its version (VERSION in RolloverApp.java), word lists, fonts and pictures with
# the Java version.
#
# Usage: ./build-web.sh [--force]
#   --force   replace the files if this version was already built

set -euo pipefail
cd "$(dirname "$0")"

RESOURCES=src/main/resources/com/pump/rollover
WORDS=src/main/resources/com/pump/words
APP=src/main/java/com/pump/rollover/RolloverApp.java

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

SITE=releases/$VERSION/web
# this is part of a permanent address, so don't rename it
LATEST=rollover
ZIP=releases/$VERSION/Rollover-$VERSION-web.zip
for OUTPUT in "$SITE" "$ZIP"; do
	if [[ -e $OUTPUT && $FORCE == false ]]; then
		fail "$OUTPUT already exists. Change VERSION in $APP, or use --force to replace it."
	fi
done

BUILD=$(mktemp -d)
trap 'rm -rf "$BUILD"' EXIT
mkdir -p "$BUILD/web/fonts" "$BUILD/web/images"
cp web/*.js web/*.css "$BUILD/web/"
sed "s/{{VERSION}}/$VERSION/" web/index.html > "$BUILD/web/index.html"

# Write a word list, without its comments, as a line of JavaScript. A page that isn't on a web host can't read text files.
write_words() {
	printf "const %s = '%s'.split(' ');\n" "$1" "$(grep -v '^#' "$WORDS/$2" | tr -s '[:space:]' ' ' | tr '[:lower:]' '[:upper:]' | sed 's/^ //; s/ $//')"
}
{
	echo "// build-web.sh makes this file from $WORDS"
	write_words ANSWERS answers.txt
	write_words GUESSES enable1_5_letter_words.txt
} > "$BUILD/web/words.js"

cp "$RESOURCES"/*.ttf "$RESOURCES"/*-OFL.txt "$BUILD/web/fonts/"
cp "$RESOURCES"/{icon,wordmark}.png "$BUILD/web/images/"
for SIZE in 64 180; do
	sips -z $SIZE $SIZE "$RESOURCES/dock-icon.png" --out "$BUILD/web/images/icon-$SIZE.png" > /dev/null
done
# index.html has to be at the top of the zip
(cd "$BUILD/web" && zip -qrX ../web.zip .)

# only replace existing files once everything has worked
mkdir -p "releases/$VERSION"
rm -rf "$SITE"
mv "$BUILD/web" "$SITE"
mv -f "$BUILD/web.zip" "$ZIP"
rm -rf "$LATEST"
cp -R "$SITE" "$LATEST"
echo "Built $SITE and $ZIP, and updated $LATEST/"
