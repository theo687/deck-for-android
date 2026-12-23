#!/usr/bin/env bash
# Aus einer unsigniert gebauten Deck.app eine IPA für SideStore machen: package-ipa.sh Deck.app Ziel.ipa
# Die Ad-hoc-Signatur transportiert nur die App Group; SideStore liest sie dort ab und signiert neu.
set -euo pipefail
app="$1"
ipa="$2"
rm -rf Payload
mkdir Payload
cp -R "$app" Payload/
codesign --force --sign - --entitlements iosApp/DeckWidget/DeckWidget.entitlements Payload/Deck.app/PlugIns/DeckWidget.appex
codesign --force --sign - --entitlements iosApp/Deck/Deck.entitlements Payload/Deck.app
for bundle in Payload/Deck.app Payload/Deck.app/PlugIns/DeckWidget.appex; do
  codesign -d --entitlements - --xml "$bundle" 2>/dev/null | grep -q group.de.theo687.deck
  echo "App Group in $bundle vorhanden"
done
zip -qry "$ipa" Payload
