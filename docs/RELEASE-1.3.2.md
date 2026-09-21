# Blasrohr-Wettkampf-Manager 1.3.2

Beim Entfernen eines Schützen aus der Mannschaft werden jetzt automatisch alle
seine Ergebnisse und seine Saisonmeldung in der neuesten angelegten Saison
(höchste Saison-Jahreszahl) gelöscht. Die im Fenster ausgewählte Saison spielt
dabei keine Rolle. Ergebnisse und Meldungen älterer Saisons bleiben erhalten.

Der Bestätigungsdialog erklärt diese Folgen vor dem Entfernen.

Beim Anlegen einer späteren Folgesaison bleiben die Mannschaften erhalten und
starten mit leeren Schützenlisten. Historische Saisonmeldungen und Ergebnisse
bleiben erhalten. Das nachträgliche Anlegen einer älteren Saison leert die
aktuellen Mannschaftslisten nicht.

Der Installer wurde unter derselben Versionsnummer 1.3.2 aktualisiert. Wer
1.3.2 bereits installiert hat, lädt den aktuellen Installer manuell herunter
und führt ihn erneut aus; der automatische Updatehinweis erkennt keine höhere
Versionsnummer.

Vor der Installation Änderungen speichern und synchronisieren, die Anwendung
schließen und den Installer starten. Im Online-Modus erscheint ab Version 1.3.0
beim nächsten Programmstart der Updatehinweis.

Die Servermigration V5 aus Version 1.3.1 wird vorausgesetzt. Es ist keine weitere
Servermigration nötig. Der aktualisierte Desktopclient speichert die Änderung
über die bestehende Snapshot-Synchronisation. Auch der direkte Saison-Endpunkt
des aktualisierten Servers leert beim Anlegen einer Folgesaison die aktuellen
Zuordnungen und erhöht die Datenrevision zum Schutz vor veralteten Snapshots.
