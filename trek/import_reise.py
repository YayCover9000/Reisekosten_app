#!/usr/bin/env python3
"""Legt eine Reise aus einer JSON-Datei in einer laufenden TREK-Instanz an.

Nutzt TREKs interne /api-Schnittstelle. Die ist nicht versioniert, deshalb ist
das Image in docker-compose.yml auf eine Version festgelegt.

    python3 import_reise.py reise.json
"""
import http.cookiejar
import json
import os
import sys
import urllib.error
import urllib.request

BASE = os.environ.get("TREK_URL", "http://localhost:3000")
OPENER = urllib.request.build_opener(
    urllib.request.HTTPCookieProcessor(http.cookiejar.CookieJar()))


def read_env():
    env = {}
    path = os.path.join(os.path.dirname(os.path.abspath(__file__)), ".env")
    if os.path.exists(path):
        with open(path, encoding="utf-8") as f:
            for line in f:
                if "=" in line and not line.startswith("#"):
                    key, value = line.strip().split("=", 1)
                    env[key] = value
    env.update(os.environ)
    return env


def call(method, path, body=None):
    request = urllib.request.Request(
        BASE + path, method=method,
        data=None if body is None else json.dumps(body).encode(),
        headers={"Content-Type": "application/json"})
    try:
        with OPENER.open(request, timeout=30) as response:
            return json.load(response)
    except urllib.error.HTTPError as error:
        sys.exit(f"{method} {path}: HTTP {error.code} {error.read().decode()[:400]}")


def main():
    if len(sys.argv) != 2:
        sys.exit(__doc__)
    with open(sys.argv[1], encoding="utf-8") as f:
        data = json.load(f)
    env = read_env()
    login = call("POST", "/api/auth/login",
                 {"email": env["ADMIN_EMAIL"], "password": env["ADMIN_PASSWORD"]})
    OPENER.addheaders = [("Authorization", "Bearer " + login["token"])]

    title = data["trip"]["title"]
    if any(t["title"] == title for t in call("GET", "/api/trips")["trips"]):
        sys.exit(f"Die Reise '{title}' gibt es schon, nichts geändert.")
    trip = call("POST", "/api/trips", data["trip"])["trip"]
    root = f"/api/trips/{trip['id']}"
    days = {d["date"]: d["id"] for d in call("GET", root + "/days")["days"]}

    for place in data.get("places", []):
        day = place.pop("day", None)
        created = call("POST", root + "/places", place)["place"]
        if day:
            call("POST", f"{root}/days/{days[day]}/assignments", {"place_id": created["id"]})

    stay = data.get("accommodation")
    if stay:
        hotel = call("POST", root + "/places", stay["place"])["place"]
        call("POST", root + "/accommodations", {
            "place_id": hotel["id"],
            "start_day_id": days[stay["check_in"]],
            "end_day_id": days[stay["check_out"]]})

    for booking in data.get("bookings", []):
        booking["day_id"] = days[booking["reservation_time"][:10]]
        call("POST", root + "/reservations", booking)

    for note in data.get("notes", []):
        call("POST", f"{root}/days/{days[note['day']]}/notes",
             {"text": note["text"], "time": note.get("time", "")})

    for cost in data.get("costs", []):
        call("POST", root + "/budget", cost)

    print(f"Fertig: {BASE}/trips/{trip['id']}")


if __name__ == "__main__":
    main()
