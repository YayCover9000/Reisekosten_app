# Zeitslots (TREK-Plugin)

Eigener Reiter in jeder TREK-Reise, ab TREK 5.3.0 und ohne Änderung an TREK selbst:

- **Zeitslots**: je Reisetag Beginn, Ende, Titel und Preis pro Person eintragen, ändern, löschen.
- **Freie Zeiten**: Lücken ab einer Stunde zwischen 9 und 22 Uhr. Einträge mit Uhrzeit, Buchungen und eigene Slots zählen als belegt. Ohne Ende gelten 2 Stunden. Flüge sperren zusätzlich 4 Stunden davor und 2 danach; eine Notiz, die mit "Los" beginnt, ersetzt die 4 Stunden.
- **Recherche**: zu einer freien Zeit Sehenswürdigkeiten und Aktivitäten von Wikivoyage (englisch) laden, mit Quelle, Preisangabe, Öffnungszeit und Abfragedatum. "Übernehmen" füllt das Formular, "Verwerfen" blendet den Vorschlag für diese Reise aus.
- **Summe**: Preise der Slots pro Person, je Währung. Slots ohne Preis werden gezählt, nicht geschätzt.

## Installieren

Im Ordner `trek/`:

```bash
npx trek-plugin-sdk@1.10.0 pack zeitslots --out zeitslots.zip
```

Dann in TREK unter Admin → Plugins die Datei `zeitslots.zip` hochladen und das Plugin aktivieren. TREK zeigt dabei die Rechte: eigene Datenbank, Reisen lesen, Zugriff auf `en.wikivoyage.org`.

## Grenzen

- Wikivoyage kennt Orte und Aktivitäten, aber keine Termine wie Konzerte.
- Preise und Öffnungszeiten sind freier Text von Freiwilligen und oft alt. Als Zahl wird nur eine einzelne eindeutige Angabe vorbelegt; vor dem Buchen auf der Website prüfen.
- Ob ein Ort zur gewählten Zeit offen ist, prüft das Plugin nicht.
- An Wikivoyage gehen nur der eingetippte Ort und die gewählte Seite, keine Reisedaten.
- Alle Mitglieder einer Reise sehen und ändern dieselben Slots.
- Slots einer gelöschten Reise bleiben in der Datenbank des Plugins.

## Tests

```bash
npm test
```

Braucht Node ab 22.13, keine Installation.
