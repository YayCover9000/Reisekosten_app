#!/usr/bin/env python3
"""Zeigt je Reisetag die Einträge und freien Zeiten aus TREK und summiert die Kosten.

    python3 wochenuebersicht.py [Reise-ID]      (TREK_URL für eine andere Instanz)
    python3 wochenuebersicht.py --selftest
"""
import re
import sys

import import_reise as trek

# shortcut: fixed day window and durations; use TREK's own end times once entries have them
DAY_START, DAY_END = 9 * 60, 22 * 60
ENTRY_MINUTES = 120      # assumed length of a timed entry
AFTER_LANDING = 120      # immigration and the way into town
BEFORE_TAKEOFF = 240     # only used when the day has no "Los ..." note
MIN_SLOT = 60
PRICE = re.compile(r"(\d+)(?:-(\d+))? USD")


def minutes(clock):
    hours, mins = clock.split(":")[:2]
    return int(hours) * 60 + int(mins)


def clock(value):
    return f"{value // 60:02d}:{value % 60:02d}"


def busy_blocks(date, entries, flights):
    """entries: [(time, text)], flights: [(start, end)] as ISO strings."""
    blocks = []
    leaving = [minutes(t) for t, text in entries if t and text.startswith("Los ")]
    for start, end in flights:
        if end[:10] == date:                      # arriving today
            blocks.append((DAY_START, minutes(end[11:]) + AFTER_LANDING) if start[:10] == date
                          else (DAY_START, DAY_END))
        if start[:10] == date and end[:10] != date:  # leaving overnight
            gone_from = min(leaving) if leaving else minutes(start[11:]) - BEFORE_TAKEOFF
            blocks.append((gone_from, DAY_END))
    for time, text in entries:
        if time and not text.startswith("Los "):
            blocks.append((minutes(time), minutes(time) + ENTRY_MINUTES))
    return blocks


def free_slots(blocks):
    free, cursor = [], DAY_START
    for start, end in sorted(blocks) + [(DAY_END, DAY_END)]:
        if min(start, DAY_END) - cursor >= MIN_SLOT:
            free.append((cursor, min(start, DAY_END)))
        cursor = max(cursor, end)
    return free


def costs(budget, texts, persons=1):
    """Budget items are totals; prices written into entries are per person."""
    booked = {}
    for item in budget:
        currency = item.get("currency") or "?"
        booked[currency] = booked.get(currency, 0) + (item.get("total_price") or 0)
    low = high = 0
    unpriced = []
    for text in texts:
        if not text.startswith(("Idee", "Vorschlag", "Favorit")):
            continue
        match = PRICE.search(text)
        if match:
            low += int(match[1])
            high += int(match[2] or match[1])
        else:
            unpriced.append(text)
    return booked, (low * persons, high * persons), unpriced


def selftest():
    flights = [("2027-02-01T09:55", "2027-02-01T13:05"), ("2027-02-07T18:00", "2027-02-08T07:55")]
    assert free_slots(busy_blocks("2027-02-01", [], flights)) == [(905, DAY_END)]
    assert free_slots(busy_blocks("2027-02-07", [("13:45", "Los vom Hotel")], flights)) == [(DAY_START, 825)]
    assert free_slots(busy_blocks("2027-02-08", [], flights)) == []
    assert free_slots(busy_blocks("2027-02-04", [("14:00", "a"), ("20:00", "b")], flights)) == [
        (DAY_START, 840), (960, 1200)]
    booked, planned, unpriced = costs([{"currency": "EUR", "total_price": 2}],
                                      ["Idee: a ca. 30 USD", "Vorschlag: b 42-45 USD", "Favorit: c", "Los 5 USD"])
    assert (booked, planned, unpriced) == ({"EUR": 2}, (72, 75), ["Favorit: c"])
    assert costs([], ["Idee: a 42-45 USD"], 2)[1] == (84, 90)
    print("selftest ok")


def main():
    if sys.argv[1:] == ["--selftest"]:
        return selftest()
    trip = sys.argv[1] if len(sys.argv) > 1 else "1"
    env = trek.read_env()
    login = trek.call("POST", "/api/auth/login",
                      {"email": env["ADMIN_EMAIL"], "password": env["ADMIN_PASSWORD"]})
    trek.OPENER.addheaders = [("Authorization", "Bearer " + login["token"])]
    root = f"/api/trips/{trip}"
    flights = [(r["reservation_time"], r["reservation_end_time"])
               for r in trek.call("GET", root + "/reservations")["reservations"]
               if r.get("type") == "flight" and r.get("reservation_time") and r.get("reservation_end_time")]
    texts = []
    for day in trek.call("GET", root + "/days")["days"]:
        entries = [(n.get("time") or "", n["text"])
                   for n in trek.call("GET", f"{root}/days/{day['id']}/notes")["notes"]]
        # places assigned to the day count as well
        for assignment in day.get("assignments", []):
            place = assignment.get("place", {})
            entries.append((place.get("place_time") or "", place.get("name", "")))
        texts += [text for _, text in entries]
        free = free_slots(busy_blocks(day["date"], entries, flights))
        print(f"\n{day['date']}  frei: " + (", ".join(f"{clock(a)}-{clock(b)}" for a, b in free) or "-"))
        for time, text in sorted(entries):
            print(f"    {time or '--:--'}  {text}")
    persons = int(env.get("PERSONS", "1"))
    booked, (low, high), unpriced = costs(trek.call("GET", root + "/budget")["items"], texts, persons)
    print("\nGebucht/erfasst: " + ", ".join(f"{v:.2f} {k}" for k, v in booked.items()))
    print(f"Geplante Einträge mit Preis, Personen: {persons}: {low}-{high} USD")
    for text in unpriced:
        print("Preis fehlt: " + text)


if __name__ == "__main__":
    main()
