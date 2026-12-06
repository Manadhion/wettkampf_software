package io.github.manadhion.wettkampf.view;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import io.github.manadhion.wettkampf.app.Controller;
import io.github.manadhion.wettkampf.app.MannschaftstabelleRechner;
import io.github.manadhion.wettkampf.data.Begegnung;
import io.github.manadhion.wettkampf.data.Ergebnisse;
import io.github.manadhion.wettkampf.data.Liga;
import io.github.manadhion.wettkampf.data.Mannschaft;
import io.github.manadhion.wettkampf.data.Saison;
import io.github.manadhion.wettkampf.data.SaisonSchuetze;
import io.github.manadhion.wettkampf.data.TabellenZeile;
import io.github.manadhion.wettkampf.data.Wettkampftage;
import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.beans.InvalidationListener;
import javafx.beans.Observable;
import javafx.event.ActionEvent;
import javafx.event.EventHandler;
import javafx.geometry.HPos;
import javafx.geometry.Pos;
import javafx.geometry.Rectangle2D;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.image.ImageView;
import javafx.scene.text.Text;
import javafx.scene.transform.Scale;
import javafx.stage.Screen;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import javafx.stage.WindowEvent;
import javafx.util.Duration;

/**
 * Vollbild-Anzeige für den Beamer, rotiert automatisch durch alle Ligen.
 */
public class BeamerView extends Stage {

    //Parameter
    private Controller controller;

    //Uhrzeit- und Datums-Format für die Kopfzeile
    private static final DateTimeFormatter UHR_FORMAT = DateTimeFormatter.ofPattern("HH:mm:ss");
    private static final DateTimeFormatter DATUM_FORMAT = DateTimeFormatter.ofPattern("dd.MM.yyyy");

    //wie lange eine Liga angezeigt wird, bevor zur nächsten gewechselt wird
    private static final Duration LIGA_WECHSEL = Duration.seconds(12);

    //Zeiten für das Auto-Scrollen der Einzelergebnisse: Halten oben/unten und Dauer des Scrollens
    private static final Duration SCROLL_HALT = Duration.seconds(2);
    private static final Duration SCROLL_DAUER = Duration.seconds(8);

    //Entwurfsgröße der Anzeige; der Inhalt wird auf die tatsächliche Fenstergröße skaliert
    private static final double ENTWURF_BREITE = 1920;
    private static final double ENTWURF_HOEHE = 1080;

    //angezeigter Wettkampftag, dessen Saison und alle Ligen
    private Wettkampftage tag;
    private Saison saison;
    private List<Liga> ligen;
    private int aktuelleLiga = 0;

    //Elemente die sich ständig aktualisieren
    private Text ligaText = new Text();
    private Text uhrText = new Text();
    private Text pauseText = new Text();
    private BorderPane root = new BorderPane();

    //Skalierung des Inhalts auf die Fenstergröße
    private Scale skalierung = new Scale(1, 1, 0, 0);

    //Timelines für Rotation und Uhr
    private Timeline rotation;
    private Timeline uhr;

    //ScrollPane der Einzelergebnisse und die Timeline, die sie automatisch scrollt
    private ScrollPane einzelScrollPane;
    private Timeline einzelScroll;

    //ob die Rotation gerade pausiert ist (Leertaste)
    private boolean pausiert = false;

    /**
     * Controller von außen setzen.
     * @param controller der gemeinsame Controller
     */
    public void setController(Controller controller) {
        this.controller = controller;
    }

    /**
     * Beamer-Anzeige für einen Wettkampftag aufbauen und starten.
     * @param tag Wettkampftag, der auf dem Beamer angezeigt wird
     */
    public void beamerStarten(Wettkampftage tag) {

        this.tag = tag;
        this.saison = controller.saisonMitId(tag.getSaisonID()); //Saison aus dem Tag ableiten
        this.ligen = controller.ligenVonSaison(tag.getSaisonID());

        setTitle("Beamer-Anzeige");
        initStyle(StageStyle.DECORATED); //kein Fensterrahmen UNDACORATED - zu Debugzwecken hier nur DECORATED
        setFullScreen(false);               //Vollbild true - zu debug Zwecken hier false
        setFullScreenExitHint("");         //den Standard-Hinweis ausblenden

        //nutzbare Bildschirmfläche (ohne Taskleiste) ermitteln, um das Fenster darauf zu begrenzen
        Rectangle2D bildschirm = Screen.getPrimary().getVisualBounds();

        //Fenster oben links andocken und maximieren, damit es bei langen Listen nicht über den Bildschirm hinauswächst und die Titelleiste erreichbar bleibt
        setX(bildschirm.getMinX());
        setY(bildschirm.getMinY());
        setMaximized(true);

        root.getStyleClass().add("beamer-root"); //Aufrufname für die .css Datei

        //Kopfzeile aufbauen
        root.setTop(kopfzeileAufbauen());

        //erste Liga anzeigen (oder Hinweis, wenn es keine gibt)
        seiteAktualisieren();

        //Timelines starten
        timelinesStarten();

        //Inhalt in der Entwurfsgröße aufbauen und als Ganzes auf das Fenster skalieren, damit bei jeder Beamer-Auflösung und Windows-Skalierung alles sichtbar bleibt
        root.getTransforms().add(skalierung);
        root.setMinSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
        root.setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
        Pane huelle = new Pane(root);
        huelle.getStyleClass().add("beamer-root"); //Aufrufname für die .css Datei

        //Scene auf die Bildschirmgröße festlegen, damit sie nicht auf die (evtl. riesige) Wunschgröße des Inhalts anwächst
        Scene scene = new Scene(huelle, bildschirm.getWidth(), bildschirm.getHeight());

        //bei jeder Größenänderung des Fensters die Skalierung neu berechnen
        InvalidationListener groessenAenderung = new InvalidationListener() {
            @Override
            public void invalidated(Observable o) {
                skalierungAnpassen(scene.getWidth(), scene.getHeight());
            }
        };
        scene.widthProperty().addListener(groessenAenderung);
        scene.heightProperty().addListener(groessenAenderung);
        skalierungAnpassen(scene.getWidth(), scene.getHeight());

        //beamer.css einbinden
        scene.getStylesheets().add(getClass().getResource("/io/github/manadhion/wettkampf/view/beamer.css").toExternalForm());

        //Tastatursteuerung: ESC schließt, Pfeile blättern, Leertaste pausiert
        scene.setOnKeyPressed(new EventHandler<KeyEvent>() {
            @Override
            public void handle(KeyEvent e) {
                if (e.getCode() == KeyCode.ESCAPE) {
                    BeamerView.this.close();
                } else if (e.getCode() == KeyCode.RIGHT) {
                    naechsteLiga();
                    rotationNachManuell();
                } else if (e.getCode() == KeyCode.LEFT) {
                    vorherigeLiga();
                    rotationNachManuell();
                } else if (e.getCode() == KeyCode.SPACE) {
                    pauseUmschalten();
                }
            }
        });

        //beim Schließen alle Timelines stoppen, damit nichts im Hintergrund weiterläuft
        setOnHidden(new EventHandler<WindowEvent>() {
            @Override
            public void handle(WindowEvent e) {
                timelinesStoppen();
            }
        });

        setScene(scene);
    }

    //Skalierungsfaktor so wählen, dass die Entwurfsgröße vollständig ins Fenster passt; der Inhalt füllt das Fenster dabei ganz aus
    private void skalierungAnpassen(double breite, double hoehe) {
        if (breite <= 0 || hoehe <= 0) {
            return;
        }
        double faktor = Math.min(breite / ENTWURF_BREITE, hoehe / ENTWURF_HOEHE);
        skalierung.setX(faktor);
        skalierung.setY(faktor);
        root.setPrefSize(breite / faktor, hoehe / faktor);
    }

    //Kopfzeile mit Saison, Liga-Name + Position und Uhr
    private Region kopfzeileAufbauen() {

        //obere Zeile: Saison + Wettkampftag links, Uhr rechts
        String saisonName = (saison == null) ? "?" : saison.toString();
        Text saisonText = new Text("Saison " + saisonName + "   ·   Wettkampftag " + tag.getDatum().format(DATUM_FORMAT));
        saisonText.getStyleClass().add("beamer-saison"); //Aufrufname für die .css Datei

        uhrText.getStyleClass().add("beamer-uhr"); //Aufrufname für die .css Datei

        //Pause-Anzeige, nur sichtbar wenn die Rotation pausiert ist
        pauseText.getStyleClass().add("beamer-pause"); //Aufrufname für die .css Datei

        //Abstandhalter schiebt Pause-Anzeige und Uhr nach rechts
        Region abstand = new Region();
        HBox.setHgrow(abstand, Priority.ALWAYS);

        StackPane logoLinks = logoRahmenAufbauen();
        StackPane logoRechts = logoRahmenAufbauen();

        HBox zeileOben = new HBox(logoLinks, saisonText, abstand, pauseText, uhrText, logoRechts);
        zeileOben.setAlignment(Pos.CENTER);
        zeileOben.setSpacing(20);

        //Liga-Name groß und zentriert
        ligaText.getStyleClass().add("beamer-liga"); //Aufrufname für die .css Datei
        HBox ligaZeile = new HBox(ligaText);
        ligaZeile.setAlignment(Pos.CENTER);

        VBox kopf = new VBox(zeileOben, ligaZeile);
        kopf.getStyleClass().add("beamer-kopf"); //Aufrufname für die .css Datei
        return kopf;
    }

    //Das Gau-Wappen steht links und rechts gleich groß in der Beamer-Kopfzeile.
    private StackPane logoRahmenAufbauen() {
        ImageView gauLogo = GauLogo.ansicht(70);
        StackPane logoRahmen = new StackPane(gauLogo);
        logoRahmen.getStyleClass().add("beamer-logo-rahmen");
        return logoRahmen;
    }

    //die Anzeige auf die aktuelle Liga setzen
    private void seiteAktualisieren() {

        //keine Ligen vorhanden -> Hinweis anzeigen
        if (ligen.isEmpty()) {
            ligaText.setText("Keine Ligen angelegt");
            Text hinweis = new Text("Bitte zuerst Ligen und Mannschaften anlegen.");
            hinweis.getStyleClass().add("beamer-platzhalter"); //Aufrufname für die .css Datei
            HBox box = new HBox(hinweis);
            box.setAlignment(Pos.CENTER);
            einzelScrollStoppen();
            einzelScrollPane = null;
            root.setCenter(box);
            return;
        }

        Liga liga = ligen.get(aktuelleLiga);

        //Kopfzeile: Liga-Name + Position in der Rotation
        ligaText.setText(liga.getLigaName() + "   (" + (aktuelleLiga + 1) + " / " + ligen.size() + ")");

        //Inhaltsbereich neu aufbauen (setzt dabei einzelScrollPane neu)
        root.setCenter(inhaltFuerLiga(liga));

        //Auto-Scrollen der Einzelergebnisse für die neue Tabelle starten
        einzelScrollStarten();
    }

    //Inhaltsbereich für eine Liga: Einzelergebnisse, Mannschaftstabelle und Begegnungen
    private Region inhaltFuerLiga(Liga liga) {

        //links: Einzelergebnisse aller Schützen an diesem Wettkampftag
        VBox einzel = einzelergebnisseBereich(liga);

        //rechts oben: Mannschaftstabelle der Saison
        VBox tabelle = mannschaftstabelleBereich(liga);

        //rechts unten: Begegnungen an diesem Wettkampftag
        VBox begegnung = begegnungenBereich(liga);

        VBox rechteSpalte = new VBox(tabelle, begegnung);
        rechteSpalte.getStyleClass().add("beamer-spalte"); //Aufrufname für die .css Datei
        VBox.setVgrow(tabelle, Priority.ALWAYS);
        VBox.setVgrow(begegnung, Priority.ALWAYS);
        HBox.setHgrow(rechteSpalte, Priority.ALWAYS);

        HBox.setHgrow(einzel, Priority.ALWAYS);

        HBox inhalt = new HBox(einzel, rechteSpalte);
        inhalt.getStyleClass().add("beamer-inhalt"); //Aufrufname für die .css Datei
        return inhalt;
    }

    //Bereich mit der Mannschaftstabelle einer Liga über die ganze Saison
    private VBox mannschaftstabelleBereich(Liga liga) {

        Label titelLabel = new Label("Mannschaftstabelle Saison");
        titelLabel.getStyleClass().add("beamer-bereich-titel"); //Aufrufname für die .css Datei

        VBox box = new VBox(titelLabel);
        box.getStyleClass().add("beamer-bereich"); //Aufrufname für die .css Datei

        //Tabelle der Liga über alle Wettkampftage der Saison berechnen lassen
        MannschaftstabelleRechner rechner = new MannschaftstabelleRechner(controller);
        List<TabellenZeile> zeilen = rechner.berechne(liga, tag.getSaisonID());

        //keine Mannschaften in dieser Liga -> Hinweis anzeigen
        if (zeilen.isEmpty()) {
            Text hinweis = new Text("Keine Mannschaften in dieser Liga");
            hinweis.getStyleClass().add("beamer-platzhalter"); //Aufrufname für die .css Datei
            box.getChildren().add(hinweis);
            return box;
        }

        //Tabelle mit Spalten: Platz, Mannschaft, Punkte, Ringe; nur der Mannschaftsname wird bei Platzmangel gekürzt
        GridPane tabelle = new GridPane();
        tabelle.getStyleClass().add("beamer-tabelle"); //Aufrufname für die .css Datei
        tabelle.getColumnConstraints().add(festeSpalte(HPos.LEFT));
        tabelle.getColumnConstraints().add(kuerzbareSpalte(HPos.LEFT));
        tabelle.getColumnConstraints().add(festeSpalte(HPos.CENTER));
        tabelle.getColumnConstraints().add(festeSpalte(HPos.RIGHT));

        //Kopfzeile der Tabelle
        tabelle.add(kopfZelle("Pl."), 0, 0);
        tabelle.add(kopfZelle("Mannschaft"), 1, 0);
        tabelle.add(kopfZelle("Punkte"), 2, 0);
        tabelle.add(kopfZelle("Ringe"), 3, 0);

        //je Mannschaft eine Zeile in der sortierten Reihenfolge
        int zeileNr = 1;
        for (TabellenZeile z : zeilen) {
            tabelle.add(zelle(zeileNr + "."), 0, zeileNr);
            tabelle.add(zelle(z.getMannschaft()), 1, zeileNr);
            tabelle.add(ergebnisZelle(z.getPunkte() + ":" + z.getGegenPunkte()), 2, zeileNr);
            tabelle.add(zelle(String.valueOf(z.getRinge())), 3, zeileNr);
            zeileNr++;
        }

        box.getChildren().add(tabelle);
        return box;
    }

    //Bereich mit den Begegnungen einer Liga an diesem Wettkampftag
    private VBox begegnungenBereich(Liga liga) {

        Label titelLabel = new Label("Begegnungen");
        titelLabel.getStyleClass().add("beamer-bereich-titel"); //Aufrufname für die .css Datei

        VBox box = new VBox(titelLabel);
        box.getStyleClass().add("beamer-bereich"); //Aufrufname für die .css Datei

        //alle Begegnungen dieses Wettkampftages holen
        List<Begegnung> begegnungen = controller.begegnungenAnDiesemTag(tag.getId());

        //merkt sich, ob für diese Liga überhaupt eine Begegnung dabei war
        boolean gefunden = false;

        //Tabelle mit Spalten: Heimmannschaft, Ergebnis, Gegnermannschaft; nur die Namen werden bei Platzmangel gekürzt
        GridPane tabelle = new GridPane();
        tabelle.getStyleClass().add("beamer-begegnungen"); //Aufrufname für die .css Datei
        tabelle.getColumnConstraints().add(kuerzbareSpalte(HPos.RIGHT));
        tabelle.getColumnConstraints().add(festeSpalte(HPos.CENTER));
        tabelle.getColumnConstraints().add(kuerzbareSpalte(HPos.LEFT));
        int zeileNr = 0;

        for (Begegnung b : begegnungen) {

            //Mannschaften der Begegnung holen
            Mannschaft heim = controller.mannschaftMitID(b.getHeim());
            Mannschaft gegner = controller.mannschaftMitID(b.getGegner());

            //nur Begegnungen dieser Liga anzeigen (beide Mannschaften sind in derselben Liga)
            String begegnungsLiga = b.getLiga() == null ? heim.getKlasse() : b.getLiga();
            if (!begegnungsLiga.equals(liga.getId())) {
                continue;
            }
            gefunden = true;

            //Gesamtergebnisse (Summe der besten 3 Schützen) holen
            int gesamtHeim = controller.gesamtErgebnisBeste3(heim.getId(), tag.getId());
            int gesamtGegner = controller.gesamtErgebnisBeste3(gegner.getId(), tag.getId());

            //eine Zeile je Begegnung: Heimmannschaft - Ergebnis : Ergebnis - Gegnermannschaft
            String heimName = b.getHeimName() == null ? heim.getName() : b.getHeimName();
            String gegnerName = b.getGegnerName() == null ? gegner.getName() : b.getGegnerName();
            tabelle.add(zelle(heimName), 0, zeileNr);
            tabelle.add(ergebnisZelle(gesamtHeim + " : " + gesamtGegner), 1, zeileNr);
            tabelle.add(zelle(gegnerName), 2, zeileNr);
            zeileNr++;
        }

        //keine Begegnung in dieser Liga -> Hinweis anzeigen
        if (!gefunden) {
            Text hinweis = new Text("Keine Begegnungen");
            hinweis.getStyleClass().add("beamer-platzhalter"); //Aufrufname für die .css Datei
            box.getChildren().add(hinweis);
        } else {
            box.getChildren().add(tabelle);
        }

        return box;
    }

    //Bereich mit den Einzelergebnissen aller Schützen einer Liga an diesem Wettkampftag
    private VBox einzelergebnisseBereich(Liga liga) {

        Label titelLabel = new Label("Einzelergebnisse");
        titelLabel.getStyleClass().add("beamer-bereich-titel"); //Aufrufname für die .css Datei

        VBox box = new VBox(titelLabel);
        box.getStyleClass().add("beamer-bereich"); //Aufrufname für die .css Datei

        //solange noch keine scrollbare Tabelle gebaut ist, gibt es nichts zu scrollen
        einzelScrollPane = null;

        //alle Schützen der Liga sammeln, die an diesem Wettkampftag schon ein Ergebnis geschossen haben
        List<EinzelZeile> zeilen = new ArrayList<>();
        boolean ligaHatSchuetzen = false; //merkt sich, ob die Liga überhaupt Schützen hat
        Set<String> mannschaftenDerLiga = mannschaftenDerLigaInSaison(liga);
        for (Mannschaft m : controller.alleMannschaften()) {

            //nur Mannschaften dieser Liga berücksichtigen
            if (!mannschaftenDerLiga.contains(m.getId())) {
                continue;
            }

            for (SaisonSchuetze s : controller.saisonSchuetzenVonMannschaft(tag.getSaisonID(), m.getId())) {
                ligaHatSchuetzen = true;
                Ergebnisse e = controller.ergebnisFuer(s.getSchuetzeID(), tag.getId());

                //Schützen ohne Ergebnis werden auf dem Beamer nicht angezeigt
                if (e == null) {
                    continue;
                }
                zeilen.add(new EinzelZeile(s.getVorname() + " " + s.getNachname(),
                        s.getMannschaftName(), e.getErgebnis()));
            }
        }

        //nichts anzuzeigen -> passenden Hinweis zeigen: entweder hat noch niemand geschossen oder die Liga hat keine Schützen
        if (zeilen.isEmpty()) {
            String hinweisText = ligaHatSchuetzen ? "Noch keine Ergebnisse" : "Keine Schützen in dieser Liga";
            Text hinweis = new Text(hinweisText);
            hinweis.getStyleClass().add("beamer-platzhalter"); //Aufrufname für die .css Datei
            box.getChildren().add(hinweis);
            return box;
        }

        //nach Ergebnis absteigend sortieren, die besten Schützen zuerst
        Collections.sort(zeilen, new Comparator<EinzelZeile>() {
            @Override
            public int compare(EinzelZeile a, EinzelZeile b) {
                return b.ergebnis - a.ergebnis;
            }
        });

        //Tabelle mit Spalten: Platz, Name, Mannschaft, Ergebnis; Platz und Ergebnis bleiben immer sichtbar, lange Namen werden gekürzt
        GridPane tabelle = new GridPane();
        tabelle.getStyleClass().add("beamer-tabelle"); //Aufrufname für die .css Datei
        tabelle.getColumnConstraints().add(festeSpalte(HPos.LEFT));
        tabelle.getColumnConstraints().add(kuerzbareSpalte(HPos.LEFT));
        tabelle.getColumnConstraints().add(kuerzbareSpalte(HPos.LEFT));
        tabelle.getColumnConstraints().add(festeSpalte(HPos.RIGHT));

        //Kopfzeile der Tabelle
        tabelle.add(kopfZelle("Pl."), 0, 0);
        tabelle.add(kopfZelle("Name"), 1, 0);
        tabelle.add(kopfZelle("Mannschaft"), 2, 0);
        tabelle.add(kopfZelle("Ergebnis"), 3, 0);

        //je Schütze eine Zeile mit fortlaufender Platznummer
        int zeileNr = 1;
        for (EinzelZeile z : zeilen) {

            tabelle.add(zelle(zeileNr + "."), 0, zeileNr);
            tabelle.add(zelle(z.name), 1, zeileNr);
            tabelle.add(zelle(z.mannschaft), 2, zeileNr);
            tabelle.add(ergebnisZelle(String.valueOf(z.ergebnis)), 3, zeileNr);

            zeileNr++;
        }

        //Tabelle scrollbar machen, damit lange Listen automatisch durchlaufen können
        ScrollPane scroll = new ScrollPane(tabelle);
        scroll.getStyleClass().add("beamer-scroll"); //Aufrufname für die .css Datei
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER); //keine sichtbaren Scrollbalken
        scroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        VBox.setVgrow(scroll, Priority.ALWAYS);

        einzelScrollPane = scroll;
        box.getChildren().add(scroll);
        return box;
    }

    //Mannschaften anhand der bei den Begegnungen gespeicherten historischen Liga bestimmen
    private Set<String> mannschaftenDerLigaInSaison(Liga liga) {
        Set<String> mannschaften = new HashSet<>();
        for (Wettkampftage saisonTag : controller.wettkampftageVonSaison(tag.getSaisonID())) {
            for (Begegnung b : controller.begegnungenAnDiesemTag(saisonTag.getId())) {
                Mannschaft heim = controller.mannschaftMitID(b.getHeim());
                String begegnungsLiga = b.getLiga() == null ? heim.getKlasse() : b.getLiga();
                if (begegnungsLiga.equals(liga.getId())) {
                    mannschaften.add(b.getHeim());
                    mannschaften.add(b.getGegner());
                }
            }
        }
        return mannschaften;
    }

    //Tabellenspalte, die nie schmaler als ihr Inhalt wird (Platz, Punkte, Ergebnisse)
    private ColumnConstraints festeSpalte(HPos ausrichtung) {
        ColumnConstraints spalte = new ColumnConstraints();
        spalte.setMinWidth(Region.USE_PREF_SIZE);
        spalte.setHalignment(ausrichtung);
        return spalte;
    }

    //Tabellenspalte, die bei Platzmangel schmaler wird; zu lange Namen enden dann mit "…"
    private ColumnConstraints kuerzbareSpalte(HPos ausrichtung) {
        ColumnConstraints spalte = new ColumnConstraints();
        spalte.setHalignment(ausrichtung);
        return spalte;
    }

    //eine Kopf-Zelle der Tabelle
    private Label kopfZelle(String text) {
        Label l = new Label(text);
        l.getStyleClass().add("beamer-tabelle-kopf"); //Aufrufname für die .css Datei
        return l;
    }

    //eine normale Zelle der Tabelle
    private Label zelle(String text) {
        Label l = new Label(text);
        l.getStyleClass().add("beamer-zeile"); //Aufrufname für die .css Datei
        return l;
    }

    //eine Ergebnis-Zelle der Tabelle (hervorgehoben)
    private Label ergebnisZelle(String text) {
        Label l = new Label(text);
        l.getStyleClass().add("beamer-zeile-ergebnis"); //Aufrufname für die .css Datei
        return l;
    }

    //zur nächsten Liga wechseln (umlaufend)
    private void naechsteLiga() {
        if (ligen.isEmpty()) {
            return;
        }
        aktuelleLiga = (aktuelleLiga + 1) % ligen.size();
        seiteAktualisieren();
    }

    //zur vorherigen Liga wechseln (umlaufend)
    private void vorherigeLiga() {
        if (ligen.isEmpty()) {
            return;
        }
        aktuelleLiga = (aktuelleLiga - 1 + ligen.size()) % ligen.size();
        seiteAktualisieren();
    }

    //nach manuellem Blättern die volle Anzeigedauer neu beginnen, solange nicht pausiert ist
    private void rotationNachManuell() {
        if (rotation != null && !pausiert) {
            rotation.playFromStart();
        }
    }

    //Rotation pausieren bzw. fortsetzen
    private void pauseUmschalten() {
        pausiert = !pausiert;
        if (pausiert) {
            rotation.pause();
            pauseText.setText("⏸ Pause   ");
        } else {
            rotation.play();
            pauseText.setText("");
        }
    }

    //alle Timelines anlegen und starten
    private void timelinesStarten() {

        //Rotation: alle paar Sekunden zur nächsten Liga
        rotation = new Timeline(new KeyFrame(LIGA_WECHSEL, new EventHandler<ActionEvent>() {
            @Override
            public void handle(ActionEvent e) {
                naechsteLiga();
            }
        }));
        rotation.setCycleCount(Animation.INDEFINITE);
        rotation.play();

        //Uhr: jede Sekunde aktualisieren
        uhrText.setText(LocalTime.now().format(UHR_FORMAT));
        uhr = new Timeline(new KeyFrame(Duration.seconds(1), new EventHandler<ActionEvent>() {
            @Override
            public void handle(ActionEvent e) {
                uhrText.setText(LocalTime.now().format(UHR_FORMAT));
            }
        }));
        uhr.setCycleCount(Animation.INDEFINITE);
        uhr.play();
    }

    //Auto-Scrollen der Einzelergebnis-Tabelle starten: oben halten, runter scrollen, unten halten, dann von vorne
    private void einzelScrollStarten() {

        einzelScrollStoppen();

        //ohne scrollbare Tabelle gibt es nichts zu scrollen
        if (einzelScrollPane == null) {
            return;
        }

        ScrollPane sp = einzelScrollPane;

        //Zeitpunkte für die Stützstellen des Scrollwerts (0 = oben, 1 = unten)
        Duration scrollEnde = SCROLL_HALT.add(SCROLL_DAUER);
        Duration untenEnde = scrollEnde.add(SCROLL_HALT);

        einzelScroll = new Timeline(
            new KeyFrame(Duration.ZERO, new KeyValue(sp.vvalueProperty(), 0)),
            new KeyFrame(SCROLL_HALT, new KeyValue(sp.vvalueProperty(), 0)),   //oben halten
            new KeyFrame(scrollEnde, new KeyValue(sp.vvalueProperty(), 1)),    //langsam nach unten
            new KeyFrame(untenEnde, new KeyValue(sp.vvalueProperty(), 1))      //unten halten
        );

        //am Ende jedes Durchlaufs springt die Timeline zurück auf den Anfang (oben)
        einzelScroll.setCycleCount(Animation.INDEFINITE);
        einzelScroll.play();
    }

    //Auto-Scrollen stoppen
    private void einzelScrollStoppen() {
        if (einzelScroll != null) {
            einzelScroll.stop();
            einzelScroll = null;
        }
    }

    //alle Timelines stoppen
    private void timelinesStoppen() {
        if (rotation != null) {
            rotation.stop();
        }
        if (uhr != null) {
            uhr.stop();
        }
        einzelScrollStoppen();
    }

    //eine Zeile der Einzelergebnis-Tabelle: Schützenname, Mannschaft und geschossenes Ergebnis
    private static class EinzelZeile {

        private String name;
        private String mannschaft;
        private int ergebnis;

        private EinzelZeile(String name, String mannschaft, int ergebnis) {
            this.name = name;
            this.mannschaft = mannschaft;
            this.ergebnis = ergebnis;
        }
    }

}
