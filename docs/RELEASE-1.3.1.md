# Blasrohr-Wettkampf-Manager 1.3.1

- Der Minus-Button beim Schützen entfernt die aktuelle Mannschaftszuordnung.
- Bisherige Ergebnisse, Saisonmeldungen und historische Mannschaftswertungen bleiben erhalten.
- Bestätigungsdialog und Tooltip beschreiben das Entfernen des Schützen korrekt.

## Installation

Vor dem Update alle Änderungen speichern und synchronisieren, das Programm schließen
und den Installer starten. Ab Version 1.3.0 erscheint im Online-Modus beim nächsten
Programmstart automatisch ein Hinweis auf diese neue Version.

## Server

Zuerst den Server aktualisieren: Flyway-Migration V5 erlaubt Schützen ohne aktuelle
Mannschaft. Bestehende Saisonmeldungen und Ergebnisse werden dabei nicht verändert.
Anschließend Desktopversion 1.3.1 verteilen.
