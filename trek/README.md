# Reiseplaner auf Basis von TREK

[TREK](https://github.com/liketrek/TREK) läuft als Container; `import_reise.py` legt eine Reise
aus einer JSON-Datei darin an. Benötigt Docker und Python 3.

1. `.env.example` nach `.env` kopieren und ein eigenes Passwort setzen.
2. `docker compose up -d`
3. `reise.example.json` nach `reise.json` kopieren und anpassen.
4. `python3 import_reise.py reise.json`
5. http://localhost:3000 öffnen. Beim ersten Login verlangt TREK ein neues Passwort
   (danach auch in `.env` ändern, falls weitere Reisen importiert werden sollen).

`python3 wochenuebersicht.py` zeigt je Reisetag Einträge, freie Zeiten und Kosten
(Einträge mit Uhrzeit zählen pauschal 2 Stunden). `PERSONS=2` in `.env` rechnet die Preise
pro Person aus den Einträgen für zwei.

Der Reiter „Zeitslots“ im Reiseplaner (eigene Slots, freie Zeiten, Vorschläge aus Wikivoyage) ist
ein TREK-Plugin: [zeitslots/README.md](zeitslots/README.md).

`.env`, `reise.json`, `data/` und `uploads/` sind in `.gitignore`: Dieses Repo ist öffentlich,
persönliche Reisedaten gehören nicht hinein.

Noch offen: Veranstaltungen zum Reisezeitraum automatisch finden (z. B. Carnegie Hall).
