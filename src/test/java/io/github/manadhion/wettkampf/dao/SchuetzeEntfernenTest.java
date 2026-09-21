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
    void migriertBestehendeTabelleUndErhaeltErgebnisseSowieSaisonmeldungen() throws Exception {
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
        for (String saison : List.of("alt", "neu")) {
            service.saisonAnlegen(new Saison(saison, saison.equals("alt") ? 2526 : 2627));
            service.wettkampftagAnlegen(new Wettkampftage(saison,
                    LocalDate.of(saison.equals("alt") ? 2025 : 2026, 9, 1), "Verein", saison));
            service.ergebnisSpeichern("s", saison, 552);
        }

        service.initialisieren();
        assertEquals(1, service.schuetzeAusMannschaftEntfernen("s"));
        service.initialisieren(); // Erneutes Öffnen darf die entfernte Zuordnung nicht wiederherstellen.
        assertTrue(service.schuetzenVonMannschaft("team").isEmpty());
        for (String saison : List.of("alt", "neu")) {
            assertEquals(552, service.ergebnisFuer("s", saison).getErgebnis());
            assertEquals(552, service.gesamtErgebnisBeste3("team", saison));
            assertEquals("team", service.saisonSchuetzeFinden(saison, "s").getMannschaftID());
        }
        assertEquals(0, service.schuetzeAusMannschaftEntfernen("fehlt"));
        try (Connection con = DBController.getConnection(); Statement stmt = con.createStatement();
                var rs = stmt.executeQuery("PRAGMA foreign_key_check")) {
            assertFalse(rs.next());
        }
    }
}
