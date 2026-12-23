#!/usr/bin/env python3
"""Versionsnummern für Releases und die SideStore-Quelle (apps.json).

    release.py version v0.2.0-beta.1          gibt DECK_VERSION_*-Zeilen für GITHUB_ENV aus
    release.py source releases.json apps.json erzeugt die Quelle aus der GitHub-Releases-Liste
"""
import json
import re
import sys

REPO = "theo687/deck-client"
ICON = f"https://raw.githubusercontent.com/{REPO}/main/iosApp/Deck/Assets.xcassets/AppIcon.appiconset/AppIcon.png"


def version(tag):
    """(Name, Basis, Code): Major*1000000 + Minor*10000 + Patch*100 + Beta-Nr. (Vollversion = 99)."""
    name = tag.removeprefix("v")
    base, dash, pre = name.partition("-")
    parts = [int(p) for p in base.split(".")]
    major, minor, patch = (parts + [0, 0])[:3]
    number = 99
    if dash:
        match = re.search(r"\d+$", pre)
        number = min(int(match.group()), 98) if match else 0
    return name, f"{major}.{minor}.{patch}", major * 1_000_000 + minor * 10_000 + patch * 100 + number


def source(releases):
    """Alle Releases mit IPA, neueste zuerst (SideStore nimmt den ersten Eintrag als aktuell)."""
    versions = []
    for release in releases:
        if release.get("draft"):
            continue
        ipa = next((a for a in release.get("assets", []) if a["name"].endswith(".ipa")), None)
        if ipa is None:
            continue
        name, base, code = version(release["tag_name"])
        versions.append({
            "version": base,
            "buildVersion": str(code),
            "marketingVersion": name,
            "date": release["published_at"],
            "localizedDescription": (release.get("body") or "").strip() or name,
            "downloadURL": ipa["browser_download_url"],
            "size": ipa["size"],
            "minOSVersion": "16.0",
        })
    versions.sort(key=lambda v: int(v["buildVersion"]), reverse=True)
    app = {
        "name": "Deck",
        "bundleIdentifier": "de.theo687.deck",
        "developerName": "theo687",
        "subtitle": "Nextcloud Deck für unterwegs",
        "localizedDescription": "Boards, Aufgaben und Änderungen aus Nextcloud Deck.",
        "iconURL": ICON,
        "tintColor": "#A9C4EB",
        "category": "utilities",
        "appPermissions": {"entitlements": ["com.apple.security.application-groups"], "privacy": {}},
        "versions": versions,
    }
    return {
        "name": "Deck",
        "identifier": "de.theo687.deck.source",
        "iconURL": ICON,
        "website": f"https://github.com/{REPO}",
        "apps": [app] if versions else [],
        "news": [],
    }


if __name__ == "__main__":
    if sys.argv[1] == "version":
        name, base, code = version(sys.argv[2])
        print(f"DECK_VERSION_NAME={name}\nDECK_VERSION_BASE={base}\nDECK_VERSION_CODE={code}")
    elif sys.argv[1] == "source":
        with open(sys.argv[2], encoding="utf-8") as file:
            result = source(json.load(file))
        with open(sys.argv[3], "w", encoding="utf-8") as file:
            json.dump(result, file, ensure_ascii=False, indent=2)
    else:
        sys.exit(__doc__)
