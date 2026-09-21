package io.github.manadhion.wettkampf.dao;

import static org.junit.jupiter.api.Assertions.*;

import java.sql.Connection;
import java.sql.Statement;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;

import io.github.manadhion.wettkampf.app.DBController;
import io.github.manadhion.wettkampf.app.LokalerWettkampfDatenService;
import io.github.manadhion.wettkampf.data.*;

class SchuetzeEntfernenTest extends SQLiteTestbasis {
    @Test
    void folgesaisonStartetOhneSchuetzenUndBewahrtHistorie() throws Exception {
        var service = new LokalerWettkampfDatenService();
        service.saisonAnlegen(new Saison("alt", 2627));
        service.altersklasseAnlegen(new Altersklasse("klasse", "Herren"));
        service.mannschaftAnlegen(new Mannschaft("team", "Team", null, null));
        service.schuetzeAnlegen(new Schuetze("s", "Max", "Muster", "team", "klasse"));
        service.wettkampftagAnlegen(new Wettkampftage("tag", LocalDate.of(2026, 9, 20), "Verein", "alt"));
        service.ergebnisSpeichern("s", "tag", 552);
        service.saisonAnlegen(new Saison("historisch", 2526));
        assertEquals(1, service.schuetzenVonMannschaft("team").size());
        service.saisonAnlegen(new Saison("neu", 2728));
        assertTrue(service.schuetzenVonMannschaft("team").isEmpty());
        assertEquals(1, service.alleMannschaften().size());
        assertEquals(552, service.gesamtErgebnisBeste3("team", "tag"));
        assertEquals("team", service.saisonSchuetzeFinden("alt", "s").getMannschaftID());
        assertNull(service.saisonSchuetzeFinden("neu", "s"));
        service.schuetzeAktualisieren(new Schuetze("s", "Max", "Muster", "team", "klasse"));
        service.saisonAnlegen(new Saison("duplikat", 2728));
        assertEquals(1, service.schuetzenVonMannschaft("team").size());
    }

    @Test
    void migriertUndEntferntNurErgebnisseUndMeldungDerNeuestenSaison() throws Exception {
        // Alte Tabellenform nachbilden, inklusive der bisherigen NOT-NULL-Bedingung.
        try (Connection con = DBController.getConnection(); Statement stmt = con.createStatement()) {
            stmt.execute("PRAGMA foreign_keys=OFF");
            stmt.execute("DROP TABLE schuetze");
            stmt.execute("CREATE TABLE schuetze (id TEXT PRIMARY KEY, vorname TEXT NOT NULL, "
                    + "nachname TEXT NOT NULL, mannschaftid TEXT REFERENCES mannschaft(id) NOT NULL, "
                    + "altersKlasse TEXT REFERENCES altersklasse(id) NOT NULL)");
        }
        var service = new LokalerWettkampfDatenService();
        service.altersklasseAnlegen(new Altersklasse("klasse", "Herren"));
        service.ligaAnlegen(new Liga("liga", "Gauliga", 1));
        service.mannschaftAnlegen(new Mannschaft("team", "Team", "liga", null));
        service.schuetzeAnlegen(new Schuetze("s", "Max", "Muster", "team", "klasse"));
        service.initialisieren();
        for (String saison : List.of("alt", "neu")) {
            service.saisonAnlegen(new Saison(saison, saison.equals("alt") ? 2526 : 2627));
            service.schuetzeAktualisieren(new Schuetze("s", "Max", "Muster", "team", "klasse"));
            service.wettkampftagAnlegen(new Wettkampftage(saison,
                    LocalDate.of(saison.equals("alt") ? 2025 : 2026, 9, 1), "Verein", saison));
            service.ergebnisSpeichern("s", saison, 552);
        }

        service.wettkampftagAnlegen(new Wettkampftage("zweiter", LocalDate.of(2026, 9, 2), "Verein", "neu"));
        service.ergebnisSpeichern("s", "zweiter", 540);
        service.schuetzeAnlegen(new Schuetze("anderer", "Anna", "Muster", "team", "klasse"));
        service.ergebnisSpeichern("anderer", "neu", 500);
        service.initialisieren();
        assertEquals(1, service.schuetzeAusMannschaftEntfernen("s"));
        service.initialisieren(); // Erneutes Öffnen darf die entfernte Zuordnung nicht wiederherstellen.
        assertEquals(List.of("anderer"), service.schuetzenVonMannschaft("team").stream().map(Schuetze::getId).toList());
        assertEquals(552, service.ergebnisFuer("s", "alt").getErgebnis());
        assertEquals(552, service.gesamtErgebnisBeste3("team", "alt"));
        assertEquals("team", service.saisonSchuetzeFinden("alt", "s").getMannschaftID());
        assertNull(service.ergebnisFuer("s", "neu"));
        assertNull(service.saisonSchuetzeFinden("neu", "s"));
        assertNull(service.ergebnisFuer("s", "zweiter"));
        assertEquals(500, service.gesamtErgebnisBeste3("team", "neu"));
        assertEquals(0, service.schuetzeAusMannschaftEntfernen("fehlt"));
        try (Connection con = DBController.getConnection(); Statement stmt = con.createStatement();
                var rs = stmt.executeQuery("PRAGMA foreign_key_check")) {
            assertFalse(rs.next());
        }
    }
}
