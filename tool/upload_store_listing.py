#!/usr/bin/env python3
"""Puts the texts and the screenshots of the store listing on Google Play.

  PLAY_STORE_JSON_KEY=... tool/upload_store_listing.py [--publish]

The workflow store-listing.yaml runs it with the key of the repository. Without
--publish Google only checks the changes, and the listing stays as it is. The
title and the texts are those of fastlane/metadata/android, the pictures those
of docs/play-store-screenshots. Languages without pictures show the ones of the
default language. Needs google-auth and requests.
"""

import argparse
import html
import json
import os
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
PACKAGE = "de.ericz.worldclockv2"
HOST = "https://androidpublisher.googleapis.com"
API = f"/androidpublisher/v3/applications/{PACKAGE}/edits"
LIMITS = {"title": 30, "shortDescription": 80, "fullDescription": 4000}

# Where the pictures of a language are, and how many Google Play takes.
IMAGES = {"phoneScreenshots": "", "sevenInchScreenshots": "tablet-7", "tenInchScreenshots": "tablet-10"}
MOST_IMAGES = 8


def plain(text):
    """The description without its HTML, which only the F-Droid stores need."""
    text = re.sub(r"\s*<li>", "\n- ", text)
    text = re.sub(r"</p>\s*<ul>|</?ul>|</li>", "", text)
    text = re.sub(r"\s*<p>", "\n\n", text)
    text = html.unescape(re.sub(r"<[^>]+>", "", text))
    return re.sub(r"\n{3,}", "\n\n", text).strip()


def listing(folder):
    def read(name):
        return (folder / f"{name}.txt").read_text(encoding="utf-8").strip()

    texts = {
        "title": read("title"),
        "shortDescription": read("short_description"),
        "fullDescription": plain(read("full_description")),
    }
    for key, limit in LIMITS.items():
        if not 0 < len(texts[key]) <= limit:
            sys.exit(f"{folder.name}: {key} has {len(texts[key])} characters, allowed are {limit}.")
    return texts


def pictures(language):
    """The pictures of each kind; a kind without any is left as it is."""
    found = {}
    for kind, folder in IMAGES.items():
        files = sorted((ROOT / "docs/play-store-screenshots" / language / folder).glob("*.jpg"))
        if len(files) > MOST_IMAGES:
            sys.exit(f"{language}: {len(files)} {kind}, allowed are {MOST_IMAGES}.")
        if files:
            found[kind] = files
    return found


def session():
    from google.auth.transport.requests import AuthorizedSession
    from google.oauth2 import service_account

    key = json.loads(os.environ["PLAY_STORE_JSON_KEY"])
    scopes = ["https://www.googleapis.com/auth/androidpublisher"]
    return AuthorizedSession(service_account.Credentials.from_service_account_info(key, scopes=scopes))


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--publish", action="store_true", help="change the listing, not only check it")
    options = parser.parse_args()

    texts = {folder.name: listing(folder) for folder in sorted((ROOT / "fastlane/metadata/android").iterdir())}
    google = session()

    def call(method, path, **rest):
        answer = google.request(method, HOST + path, timeout=120, **rest)
        if not answer.ok:
            sys.exit(f"{method} {path.rsplit('/edits', 1)[-1]}: {answer.status_code} {answer.text}")
        return answer.json() if answer.content else {}

    edit = f"{API}/{call('POST', API)['id']}"
    known = {entry["language"]: entry for entry in call("GET", f"{edit}/listings").get("listings", [])}
    for language, new in texts.items():
        # Keeps what is not in the repository, such as a video.
        call("PUT", f"{edit}/listings/{language}", json={**known.get(language, {}), "language": language, **new})
        counts = []
        for kind, files in pictures(language).items():
            call("DELETE", f"{edit}/listings/{language}/{kind}")
            for file in files:
                call(
                    "POST", f"/upload{edit}/listings/{language}/{kind}", params={"uploadType": "media"},
                    data=file.read_bytes(), headers={"Content-Type": "image/jpeg"},
                )
            counts.append(f"{len(files)} {kind}")
        print(f"{language}{'' if language in known else ' (new)'}: texts, {', '.join(counts) or 'no pictures'}", flush=True)

    call("POST", f"{edit}:validate")
    if options.publish:
        call("POST", f"{edit}:commit")
        print("Sent to Google Play, which reviews the changes before they are shown.")
    else:
        call("DELETE", edit)
        print("Google Play would take the changes. Nothing was changed.")


if __name__ == "__main__":
    main()
