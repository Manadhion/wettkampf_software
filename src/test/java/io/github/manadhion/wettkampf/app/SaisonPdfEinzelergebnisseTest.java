package io.github.manadhion.wettkampf.app;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.time.LocalDate;
import java.util.prefs.Preferences;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.lowagie.text.pdf.PdfReader;
import com.lowagie.text.pdf.parser.PdfTextExtractor;

import io.github.manadhion.wettkampf.data.Altersklasse;
import io.github.manadhion.wettkampf.data.Begegnung;
import io.github.manadhion.wettkampf.data.Liga;
import io.github.manadhion.wettkampf.data.Mannschaft;
import io.github.manadhion.wettkampf.data.Saison;
import io.github.manadhion.wettkampf.data.SaisonSchuetze;
import io.github.manadhion.wettkampf.data.Schuetze;
import io.github.manadhion.wettkampf.data.Wettkampftage;

class SaisonPdfEinzelergebnisseTest {

    @TempDir
    Path temporaererOrdner;

    private String vorherigerDatenbankpfad;
    private LokalerWettkampfDatenService service;
    private Saison saison;
    private Altersklasse altersklasse;

    @BeforeEach
    void testdatenbankVorbereiten() {
        vorherigerDatenbankpfad = DBController.getDatenbankPfad();
        DBController.setDatenbankPfad(temporaererOrdner.resolve("einzelergebnisse.db").toString());
    }

    @AfterEach
    void datenbankpfadWiederherstellen() {
        if (vorherigerDatenbankpfad == null) {
            Preferences.userNodeForPackage(DBController.class).remove("datenbankPfad");
        } else {
            DBController.setDatenbankPfad(vorherigerDatenbankpfad);
        }
    }

    @Test
    void einzelergebnisseSindNachDurchschnittAbsteigendSortiert() throws Exception {
        service = new LokalerWettkampfDatenService();
        Controller controller = new Controller(service);
        controller.createTableIfNotExists();

        saison = new Saison(2627);
        altersklasse = new Altersklasse("Herren");
        Liga liga = new Liga("Gauliga", 1);
        Wettkampftage tag1 = new Wettkampftage(LocalDate.of(2026, 9, 20), "Zahlbach", saison.getId());
        Wettkampftage tag2 = new Wettkampftage(LocalDate.of(2026, 10, 11), "Nüdlingen", saison.getId());
        Mannschaft heim = new Mannschaft("Heimverein 1", liga.getId());
        Mannschaft gegner = new Mannschaft("Gastverein 1", liga.getId());

        service.saisonAnlegen(saison);
        service.altersklasseAnlegen(altersklasse);
        service.ligaAnlegen(liga);
        service.wettkampftagAnlegen(tag1);
        service.wettkampftagAnlegen(tag2);
        service.mannschaftAnlegen(heim);
        service.mannschaftAnlegen(gegner);
        service.begegnungAnlegen(new Begegnung(heim.getId(), gegner.getId(), tag1.getId()));

        //Durchschnitte: Clever 570, Alt 555, Dorn 555, Bauer ohne Ergebnis
        Schuetze alt = schuetzeMelden("Anton", "Alt", heim);
        Schuetze bauer = schuetzeMelden("Berta", "Bauer", heim);
        Schuetze clever = schuetzeMelden("Carl", "Clever", gegner);
        Schuetze dorn = schuetzeMelden("Dora", "Dorn", gegner);
        service.ergebnisSpeichern(alt.getId(), tag1.getId(), 550);
        service.ergebnisSpeichern(alt.getId(), tag2.getId(), 560);
        service.ergebnisSpeichern(clever.getId(), tag1.getId(), 570);
        service.ergebnisSpeichern(dorn.getId(), tag2.getId(), 555);

        Path datei = temporaererOrdner.resolve("saison.pdf");
        new SaisonPdf(controller).erstelle(tag2, datei.toFile());

        String text;
        PdfReader pdf = new PdfReader(datei.toString());
        try {
            text = new PdfTextExtractor(pdf).getTextFromPage(1);
        } finally {
            pdf.close();
        }

        int posClever = text.indexOf("Clever Carl");
        int posAlt = text.indexOf("Alt Anton");
        int posDorn = text.indexOf("Dorn Dora");
        int posBauer = text.indexOf(bauer.getNachname() + " " + bauer.getVorname());

        assertTrue(posClever >= 0 && posAlt >= 0 && posDorn >= 0 && posBauer >= 0, text);
        assertTrue(posClever < posAlt, "Höchster Durchschnitt steht oben");
        assertTrue(posAlt < posDorn, "Bei gleichem Durchschnitt wird nach Name sortiert");
        assertTrue(posDorn < posBauer, "Schützen ohne Ergebnis stehen am Ende");

        assertTrue(zeileMit(text, "Clever Carl").startsWith("1."), text);
        assertTrue(zeileMit(text, "Alt Anton").startsWith("2."), text);
        assertTrue(zeileMit(text, "Dorn Dora").startsWith("3."), text);
        assertTrue(zeileMit(text, "Bauer Berta").startsWith("Heimverein"), "Schützen ohne Ergebnis erhalten keinen Rang");
    }

    private String zeileMit(String text, String name) {
        for (String zeile : text.split("\\R")) {
            if (zeile.contains(name)) {
                return zeile.strip();
            }
        }
        return "";
    }

    private Schuetze schuetzeMelden(String vorname, String nachname, Mannschaft mannschaft) {
        Schuetze schuetze = new Schuetze(vorname, nachname, mannschaft.getId(), altersklasse.getId());
        service.schuetzeAnlegen(schuetze);
        service.saisonSchuetzeSpeichern(new SaisonSchuetze(saison.getId(), schuetze.getId(), vorname, nachname,
                mannschaft.getId(), mannschaft.getName(), altersklasse.getId(), altersklasse.getKlassenName()));
        return schuetze;
    }
}
