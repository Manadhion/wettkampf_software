package io.github.manadhion.wettkampf.app;

import java.awt.Color;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.net.URL;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import com.lowagie.text.Document;
import com.lowagie.text.DocumentException;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.Image;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;

import io.github.manadhion.wettkampf.data.Begegnung;
import io.github.manadhion.wettkampf.data.Ergebnisse;
import io.github.manadhion.wettkampf.data.Liga;
import io.github.manadhion.wettkampf.data.Mannschaft;
import io.github.manadhion.wettkampf.data.Saison;
import io.github.manadhion.wettkampf.data.SaisonSchuetze;
import io.github.manadhion.wettkampf.data.TabellenZeile;
import io.github.manadhion.wettkampf.data.Wettkampftage;

/**
 * Erzeugt das Saison-PDF: je Liga die Einzel- und Mannschaftsergebnisse bis zu einem Stichtag.
 */
public class SaisonPdf {

    private static final String GAULOGO_RESSOURCE = "/io/github/manadhion/wettkampf/gaulogo.png";

    //Datumsformat für Kopfzeilen und Rundenüberschriften
    private static final DateTimeFormatter DATUM_FORMAT = DateTimeFormatter.ofPattern("dd.MM.yyyy");

    //Schriften für Titel, Untertitel, Abschnitte, Rundenüberschriften, Tabellenkopf und Zellen
    private static final Font TITEL = new Font(Font.HELVETICA, 15, Font.BOLD);
    private static final Font UNTERTITEL = new Font(Font.HELVETICA, 10, Font.NORMAL);
    private static final Font ABSCHNITT = new Font(Font.HELVETICA, 12, Font.BOLD);
    private static final Font RUNDE = new Font(Font.HELVETICA, 10, Font.BOLD);
    private static final Font KOPF = new Font(Font.HELVETICA, 9, Font.BOLD);
    private static final Font ZELLE = new Font(Font.HELVETICA, 9, Font.NORMAL);

    //Hintergrundfarbe für die Kopfzeilen der Tabellen
    private static final Color KOPF_HG = new Color(228, 228, 228);

    //holt die Daten über den Controller
    private Controller controller;

    /**
     * Legt den PDF-Ersteller an.
     * @param controller Controller, über den die Daten geholt werden
     */
    public SaisonPdf(Controller controller) {
        this.controller = controller;
    }

    /**
     * Saisondaten bis zum Stichtag als PDF in die Datei schreiben.
     * @param stichtag Wettkampftag, bis zu dem die Daten ausgegeben werden (einschließlich)
     * @param datei Zieldatei für das PDF
     * @throws DocumentException wenn das PDF nicht aufgebaut werden kann
     * @throws IOException wenn die Datei nicht geschrieben werden kann
     */
    public void erstelle(Wettkampftage stichtag, File datei) throws DocumentException, IOException {

        Saison saison = controller.saisonMitId(stichtag.getSaisonID());
        List<Wettkampftage> tage = tageBisStichtag(stichtag);
        List<Liga> ligen = controller.ligenVonSaison(saison.getId());

        //Querformat, damit die vielen Wettkampftag-Spalten der Einzelergebnisse nebeneinander passen
        try (FileOutputStream os = new FileOutputStream(datei)) {

            Document doc = new Document(PageSize.A4.rotate(), 36, 36, 40, 40);
            PdfWriter.getInstance(doc, os);
            doc.open();

            //ohne Ligen gäbe es nichts zu zeigen und das PDF hätte keine Seite
            if (ligen.isEmpty()) {
                doc.add(new Paragraph("Keine Ligen angelegt.", UNTERTITEL));
                doc.close();
                return;
            }

            //je Liga zuerst die Einzelergebnisse, dann die Mannschaftsergebnisse, jeweils auf eigener Seite
            boolean ersteLiga = true;
            for (Liga liga : ligen) {
                if (!ersteLiga) {
                    doc.newPage();
                }
                ersteLiga = false;

                einzelergebnisse(doc, liga, saison, tage);
                doc.newPage();
                mannschaftsergebnisse(doc, liga, saison, stichtag, tage);
            }

            doc.close();
        }
    }

    //Wettkampftage der Saison bis einschließlich Stichtag, nach Datum aufsteigend sortiert
    private List<Wettkampftage> tageBisStichtag(Wettkampftage stichtag) {

        List<Wettkampftage> tage = new ArrayList<>();
        for (Wettkampftage tag : controller.wettkampftageVonSaison(stichtag.getSaisonID())) {
            if (!tag.getDatum().isAfter(stichtag.getDatum())) {
                tage.add(tag);
            }
        }

        Collections.sort(tage, new Comparator<Wettkampftage>() {
            @Override
            public int compare(Wettkampftage a, Wettkampftage b) {
                return a.getDatum().compareTo(b.getDatum());
            }
        });

        return tage;
    }

    //Blatt "Einzelergebnisse" einer Liga: je Schütze eine Zeile mit Ergebnis je Wettkampftag und Durchschnitt
    private void einzelergebnisse(Document doc, Liga liga, Saison saison, List<Wettkampftage> tage)
            throws DocumentException, IOException {

        kopfbereich(doc, "Einzelergebnisse " + liga.getLigaName(), saison, tage);

        //Spalten: Rang, Verein, Name, Durchschnitt und je Wettkampftag eine RWK-Spalte
        PdfPTable tabelle = new PdfPTable(4 + tage.size());
        tabelle.setWidthPercentage(100);
        tabelle.setSpacingBefore(8);
        tabelle.setWidths(einzelBreiten(tage.size()));
        tabelle.setHeaderRows(1);

        //Kopfzeile
        tabelle.addCell(kopf("Rang", Element.ALIGN_LEFT));
        tabelle.addCell(kopf("Verein", Element.ALIGN_LEFT));
        tabelle.addCell(kopf("Name", Element.ALIGN_LEFT));
        tabelle.addCell(kopf("Durchschnitt", Element.ALIGN_RIGHT));
        int rwk = 1;
        for (int i = 0; i < tage.size(); i++) {
            tabelle.addCell(kopf("RWK " + rwk, Element.ALIGN_RIGHT));
            rwk++;
        }

        //je historischer Mannschaft der Liga deren Saisonmeldungen als Zeilen einsammeln
        List<EinzelZeile> zeilen = new ArrayList<>();
        for (Mannschaft m : mannschaftenDerLiga(liga, saison)) {
            for (SaisonSchuetze s : controller.saisonSchuetzenVonMannschaft(saison.getId(), m.getId())) {

                EinzelZeile zeile = new EinzelZeile(s.getMannschaftName(), s.getNachname() + " " + s.getVorname());

                //Ergebnisse des Schützen je Wettkampftag einsammeln, dabei Summe und Anzahl für den Durchschnitt bilden
                for (Wettkampftage tag : tage) {
                    Ergebnisse e = controller.ergebnisFuer(s.getSchuetzeID(), tag.getId());
                    if (e == null) {
                        //an diesem Tag nicht geschossen, Zelle bleibt leer
                        zeile.werte.add("");
                    } else {
                        zeile.werte.add(String.valueOf(e.getErgebnis()));
                        zeile.summe += e.getErgebnis();
                        zeile.anzahl++;
                    }
                }
                zeilen.add(zeile);
            }
        }

        //bester Durchschnitt zuerst, Schützen ohne Ergebnis ans Ende, bei Gleichstand nach Name
        Collections.sort(zeilen, new Comparator<EinzelZeile>() {
            @Override
            public int compare(EinzelZeile a, EinzelZeile b) {
                if (a.anzahl == 0 || b.anzahl == 0) {
                    if (a.anzahl != b.anzahl) {
                        return a.anzahl == 0 ? 1 : -1;
                    }
                } else {
                    int vergleich = Double.compare(b.durchschnitt(), a.durchschnitt());
                    if (vergleich != 0) {
                        return vergleich;
                    }
                }
                return a.name.compareToIgnoreCase(b.name);
            }
        });

        //Rang fortlaufend vergeben, Schützen ohne Ergebnis erhalten keinen Rang
        int rang = 1;
        for (EinzelZeile zeile : zeilen) {
            if (zeile.anzahl == 0) {
                tabelle.addCell(zelle("", Element.ALIGN_LEFT));
            } else {
                tabelle.addCell(zelle(rang + ".", Element.ALIGN_LEFT));
                rang++;
            }
            tabelle.addCell(zelle(zeile.verein, Element.ALIGN_LEFT));
            tabelle.addCell(zelle(zeile.name, Element.ALIGN_LEFT));

            //Durchschnitt nur über die tatsächlich geschossenen Wettkampftage
            String durchschnitt = (zeile.anzahl == 0) ? "" : String.format(Locale.GERMANY, "%.1f", zeile.durchschnitt());
            tabelle.addCell(zelle(durchschnitt, Element.ALIGN_RIGHT));

            for (String wert : zeile.werte) {
                tabelle.addCell(zelle(wert, Element.ALIGN_RIGHT));
            }
        }

        doc.add(tabelle);
    }

    //eine Zeile der Einzelergebnisse: Verein, Name, Ergebnis je Wettkampftag sowie Summe und Anzahl der geschossenen Tage
    private static class EinzelZeile {
        private final String verein;
        private final String name;
        private final List<String> werte = new ArrayList<>();
        private int summe;
        private int anzahl;

        private EinzelZeile(String verein, String name) {
            this.verein = verein;
            this.name = name;
        }

        //Durchschnitt über die geschossenen Wettkampftage
        private double durchschnitt() {
            return summe / (double) anzahl;
        }
    }

    private List<Mannschaft> mannschaftenDerLiga(Liga liga, Saison saison) {
        Set<String> ids = new LinkedHashSet<>();
        for (Wettkampftage tag : controller.wettkampftageVonSaison(saison.getId())) {
            for (Begegnung b : controller.begegnungenAnDiesemTag(tag.getId())) {
                Mannschaft heim = controller.mannschaftMitID(b.getHeim());
                String begegnungsLiga = b.getLiga() == null ? heim.getKlasse() : b.getLiga();
                if (begegnungsLiga.equals(liga.getId())) {
                    ids.add(b.getHeim());
                    ids.add(b.getGegner());
                }
            }
        }
        List<Mannschaft> mannschaften = new ArrayList<>();
        for (String id : ids) {
            mannschaften.add(controller.mannschaftMitID(id));
        }
        return mannschaften;
    }

    //relative Spaltenbreiten der Einzelergebnis-Tabelle: Verein und Name breiter, Rang und RWK-Spalten schmal
    private float[] einzelBreiten(int anzahlTage) {
        float[] breiten = new float[4 + anzahlTage];
        breiten[0] = 0.8f;  //Rang
        breiten[1] = 2.4f;  //Verein
        breiten[2] = 3.0f;  //Name
        breiten[3] = 1.5f;  //Durchschnitt
        for (int i = 4; i < breiten.length; i++) {
            breiten[i] = 1.1f;  //RWK-Spalten
        }
        return breiten;
    }

    //Blatt "Mannschaftsergebnisse" einer Liga: Tabelle bis Stichtag und darunter die absolvierten Wettkämpfe
    private void mannschaftsergebnisse(Document doc, Liga liga, Saison saison, Wettkampftage stichtag,
            List<Wettkampftage> tage) throws DocumentException, IOException {

        kopfbereich(doc, "Mannschaftsergebnisse " + liga.getLigaName(), saison, tage);

        //Tabelle: Rang, Mannschaft, Mannschaftspunkte, Ringe – bis zum Stichtag berechnet
        MannschaftstabelleRechner rechner = new MannschaftstabelleRechner(controller);
        List<TabellenZeile> zeilen = rechner.berechne(liga, saison.getId(), stichtag.getDatum());

        PdfPTable tabelle = new PdfPTable(4);
        tabelle.setWidthPercentage(65);
        tabelle.setHorizontalAlignment(Element.ALIGN_LEFT);
        tabelle.setSpacingBefore(8);
        tabelle.setWidths(new float[] { 1f, 4f, 2f, 2f });
        tabelle.setHeaderRows(1);

        tabelle.addCell(kopf("Rang", Element.ALIGN_LEFT));
        tabelle.addCell(kopf("Mannschaft", Element.ALIGN_LEFT));
        tabelle.addCell(kopf("Mannschaftspunkte", Element.ALIGN_CENTER));
        tabelle.addCell(kopf("Ringe", Element.ALIGN_RIGHT));

        int rang = 1;
        for (TabellenZeile z : zeilen) {
            tabelle.addCell(zelle(rang + ".", Element.ALIGN_LEFT));
            tabelle.addCell(zelle(z.getMannschaft(), Element.ALIGN_LEFT));
            tabelle.addCell(zelle(z.getPunkte() + " : " + z.getGegenPunkte(), Element.ALIGN_CENTER));
            tabelle.addCell(zelle(String.valueOf(z.getRinge()), Element.ALIGN_RIGHT));
            rang++;
        }
        doc.add(tabelle);

        //Abschnitt mit den absolvierten Wettkämpfen, eine Runde je Wettkampftag
        Paragraph abschnitt = new Paragraph("Absolvierte Wettkämpfe", ABSCHNITT);
        abschnitt.setSpacingBefore(16);
        abschnitt.setSpacingAfter(4);
        doc.add(abschnitt);

        int runde = 1;
        for (Wettkampftage tag : tage) {
            runde(doc, liga, tag, runde);
            runde++;
        }
    }

    //eine Runde: Überschrift mit Ausrichter und Datum, darunter die Begegnungen der Liga und die freien Mannschaften
    private void runde(Document doc, Liga liga, Wettkampftage tag, int nummer) throws DocumentException {

        Paragraph kopfzeile = new Paragraph(
            "Runde " + nummer + "   ·   " + tag.getAusrichterVerein() + "   ·   " + tag.getDatum().format(DATUM_FORMAT),
            RUNDE);
        kopfzeile.setSpacingBefore(10);
        kopfzeile.setSpacingAfter(2);
        doc.add(kopfzeile);

        //Begegnungen dieser Liga am Wettkampftag sammeln und merken, welche Mannschaften ein Spiel hatten
        List<Begegnung> begegnungen = new ArrayList<>();
        Set<String> beteiligt = new LinkedHashSet<>();
        for (Begegnung b : controller.begegnungenAnDiesemTag(tag.getId())) {
            Mannschaft heim = controller.mannschaftMitID(b.getHeim());
            String begegnungsLiga = b.getLiga() == null && heim != null ? heim.getKlasse() : b.getLiga();
            if (begegnungsLiga == null || !begegnungsLiga.equals(liga.getId())) {
                continue;
            }
            begegnungen.add(b);
            beteiligt.add(b.getHeim());
            beteiligt.add(b.getGegner());
        }

        //ohne eingetragene Begegnungen einen Hinweis ausgeben
        if (begegnungen.isEmpty()) {
            doc.add(new Paragraph("noch keine Begegnungen", ZELLE));
            return;
        }

        //Tabelle der Begegnungen: Heimmannschaft, Ringe, Gegnermannschaft, Begegnungspunkte
        PdfPTable tabelle = new PdfPTable(4);
        tabelle.setWidthPercentage(65);
        tabelle.setHorizontalAlignment(Element.ALIGN_LEFT);
        tabelle.setWidths(new float[] { 3.2f, 1.6f, 3.2f, 1.4f });

        for (Begegnung b : begegnungen) {
            Mannschaft heim = controller.mannschaftMitID(b.getHeim());
            Mannschaft gegner = controller.mannschaftMitID(b.getGegner());

            //Gesamtergebnisse als Summe der besten 3 Schützen
            int ringeHeim = controller.gesamtErgebnisBeste3(heim.getId(), tag.getId());
            int ringeGegner = controller.gesamtErgebnisBeste3(gegner.getId(), tag.getId());

            String heimName = b.getHeimName() == null ? heim.getName() : b.getHeimName();
            String gegnerName = b.getGegnerName() == null ? gegner.getName() : b.getGegnerName();
            tabelle.addCell(zelle(heimName, Element.ALIGN_RIGHT));
            tabelle.addCell(zelle(ringeHeim + " : " + ringeGegner, Element.ALIGN_CENTER));
            tabelle.addCell(zelle(gegnerName, Element.ALIGN_LEFT));
            tabelle.addCell(zelle(begegnungspunkte(ringeHeim, ringeGegner), Element.ALIGN_CENTER));
        }
        doc.add(tabelle);

        //Mannschaften der Liga, die an diesem Tag kein Spiel hatten (Freilos)
        List<String> frei = new ArrayList<>();
        Saison saison = controller.saisonMitId(tag.getSaisonID());
        for (Mannschaft m : mannschaftenDerLiga(liga, saison)) {
            if (!beteiligt.contains(m.getId())) {
                frei.add(mannschaftNameInSaison(m.getId(), saison));
            }
        }
        if (!frei.isEmpty()) {
            doc.add(new Paragraph("Frei: " + String.join(", ", frei), ZELLE));
        }
    }

    private String mannschaftNameInSaison(String mannschaftID, Saison saison) {
        for (Wettkampftage tag : controller.wettkampftageVonSaison(saison.getId())) {
            for (Begegnung b : controller.begegnungenAnDiesemTag(tag.getId())) {
                if (b.getHeim().equals(mannschaftID) && b.getHeimName() != null) return b.getHeimName();
                if (b.getGegner().equals(mannschaftID) && b.getGegnerName() != null) return b.getGegnerName();
            }
        }
        Mannschaft m = controller.mannschaftMitID(mannschaftID);
        return m == null ? "Unbekannte Mannschaft" : m.getName();
    }

    //Begegnungspunkte nach der 2/1/0-Regel; solange nicht beide Mannschaften geschossen haben, gibt es noch keine Punkte
    private String begegnungspunkte(int ringeHeim, int ringeGegner) {
        if (ringeHeim == 0 || ringeGegner == 0) {
            return "–";
        }
        if (ringeHeim > ringeGegner) {
            return "2 : 0";
        }
        if (ringeHeim < ringeGegner) {
            return "0 : 2";
        }
        return "1 : 1";
    }

    //Untertitel mit Saison und dem Stand bis zum letzten berücksichtigten Wettkampftag
    private Paragraph untertitel(Saison saison, List<Wettkampftage> tage) {
        String saisonName = (saison == null) ? "?" : saison.toString();
        String stand = tage.isEmpty() ? "" : tage.get(tage.size() - 1).getDatum().format(DATUM_FORMAT);
        return new Paragraph("Saison " + saisonName + "   ·   Stand: " + stand, UNTERTITEL);
    }

    //Einheitlicher Seitenkopf: fachliche Angaben links, Gau-Wappen dezent rechts
    private void kopfbereich(Document doc, String titel, Saison saison, List<Wettkampftage> tage)
            throws DocumentException, IOException {
        PdfPTable kopfbereich = new PdfPTable(2);
        kopfbereich.setWidthPercentage(100);
        kopfbereich.setWidths(new float[] { 10f, 1f });
        kopfbereich.setSpacingAfter(4);
        kopfbereich.setKeepTogether(true);

        PdfPCell textZelle = new PdfPCell();
        textZelle.setBorder(PdfPCell.NO_BORDER);
        textZelle.setPadding(0);
        textZelle.setVerticalAlignment(Element.ALIGN_TOP);
        textZelle.addElement(new Paragraph(titel, TITEL));
        textZelle.addElement(untertitel(saison, tage));
        kopfbereich.addCell(textZelle);

        URL logoUrl = SaisonPdf.class.getResource(GAULOGO_RESSOURCE);
        if (logoUrl == null) {
            throw new IOException("Gaulogo-Ressource fehlt: " + GAULOGO_RESSOURCE);
        }
        Image logo = Image.getInstance(logoUrl);
        logo.scaleToFit(48, 56);
        PdfPCell logoZelle = new PdfPCell(logo, false);
        logoZelle.setBorder(PdfPCell.NO_BORDER);
        logoZelle.setPadding(0);
        logoZelle.setHorizontalAlignment(Element.ALIGN_RIGHT);
        logoZelle.setVerticalAlignment(Element.ALIGN_TOP);
        kopfbereich.addCell(logoZelle);

        doc.add(kopfbereich);
    }

    //eine Kopf-Zelle der Tabelle
    private PdfPCell kopf(String text, int ausrichtung) {
        PdfPCell zelle = new PdfPCell(new Phrase(text, KOPF));
        zelle.setHorizontalAlignment(ausrichtung);
        zelle.setBackgroundColor(KOPF_HG);
        zelle.setPadding(4);
        return zelle;
    }

    //eine normale Zelle der Tabelle
    private PdfPCell zelle(String text, int ausrichtung) {
        PdfPCell zelle = new PdfPCell(new Phrase(text, ZELLE));
        zelle.setHorizontalAlignment(ausrichtung);
        zelle.setPadding(3);
        return zelle;
    }

}
