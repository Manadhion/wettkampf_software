package io.github.manadhion.wettkampf.dao;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

import io.github.manadhion.wettkampf.app.DBController;
import io.github.manadhion.wettkampf.data.Schuetze;


/**
 * Data Access-Objekt für die Tabelle schuetze, koordiniert Arbeiten zwischen DB und App.
 */
public class SchuetzeDAO {

    /**
     * Legt die Tabelle schuetze an, falls sie noch nicht existiert.
     */
    public void createTableIfNotExists() {
        String sql = "CREATE TABLE IF NOT EXISTS schuetze ("
                + "id TEXT PRIMARY KEY,"
                + "vorname TEXT NOT NULL,"
                + "nachname TEXT NOT NULL,"
                + "mannschaftid TEXT REFERENCES mannschaft(id),"   //Aktuelle Zuordnung; historische Meldungen bleiben separat erhalten
                + "altersKlasse TEXT REFERENCES altersklasse(id) NOT NULL"   //Welcher Altersklasse der Schütze angehört, z.B. Jugend, Herren usw.
                + ")";
        
        try (Connection con = DBController.getConnection();
            Statement stmt = con.createStatement()) {
                stmt.execute(sql);
                boolean migrationNoetig = false;
                try (ResultSet spalten = stmt.executeQuery("PRAGMA table_info(schuetze)")) {
                    while (spalten.next()) {
                        if ("mannschaftid".equalsIgnoreCase(spalten.getString("name"))) {
                            migrationNoetig = spalten.getInt("notnull") != 0;
                        }
                    }
                }
                if (migrationNoetig) {
                    // SQLite kann NOT NULL nur durch einen transaktionalen Tabellenneuaufbau entfernen.
                    stmt.execute("PRAGMA foreign_keys = OFF");
                    con.setAutoCommit(false);
                    try {
                        stmt.execute("CREATE TABLE schuetze_neu (id TEXT PRIMARY KEY, "
                                + "vorname TEXT NOT NULL, nachname TEXT NOT NULL, "
                                + "mannschaftid TEXT REFERENCES mannschaft(id), "
                                + "altersKlasse TEXT REFERENCES altersklasse(id) NOT NULL)");
                        stmt.executeUpdate("INSERT INTO schuetze_neu SELECT id,vorname,nachname,mannschaftid,altersKlasse FROM schuetze");
                        stmt.execute("DROP TABLE schuetze");
                        stmt.execute("ALTER TABLE schuetze_neu RENAME TO schuetze");
                        try (ResultSet fehler = stmt.executeQuery("PRAGMA foreign_key_check")) {
                            if (fehler.next()) throw new SQLException("Ungültige Fremdschlüssel nach Schützenmigration");
                        }
                        con.commit();
                    } catch (SQLException e) {
                        con.rollback();
                        throw e;
                    } finally {
                        con.setAutoCommit(true);
                        stmt.execute("PRAGMA foreign_keys = ON");
                    }
                }
        } catch (SQLException e) {
	        throw new RuntimeException("Tabelle 'schuetze' konnte nicht angelegt werden", e);
	    }
    }

    /**
     * Neuen Schützen in die Datenbank einfügen.
     * @param schuetze einzufügender Schütze
     */
    public void insert(Schuetze schuetze) {
        
        //erstellen oder ignorieren wenn es die Entität bereits gibt
        String sql = "INSERT OR IGNORE INTO schuetze(id, vorname, nachname, mannschaftid, altersKlasse) "
                + "VALUES(?,?,?,?,?)";

        //Verbindung zu DB und arbeit ausführen
        try (Connection con = DBController.getConnection();
				PreparedStatement ps = con.prepareStatement(sql)){
			
			//set Values
			ps.setString(1, schuetze.getId());
            ps.setString(2, schuetze.getVorname());
            ps.setString(3, schuetze.getNachname());
            ps.setString(4, schuetze.getMannschaftid());
            ps.setString(5, schuetze.getAltersKlasse());
			
			ps.executeUpdate();

		} catch (SQLException e) {
			throw new RuntimeException("Schütze konnte nicht gespeichert werden", e);
		}

    }

    /**
     * Bestehenden Schützen ändern.
     * @param schuetze Schütze mit den geänderten Werten
     */
    public void update(Schuetze schuetze) {

        String sql = "UPDATE schuetze SET vorname=?, nachname=?, mannschaftid=?, altersKlasse=? WHERE id=?";

        //Verbindung zu DB und arbeit ausführen
        try (Connection con = DBController.getConnection();
				PreparedStatement ps = con.prepareStatement(sql)){

			//set Values
            ps.setString(1, schuetze.getVorname());
            ps.setString(2, schuetze.getNachname());
            ps.setString(3, schuetze.getMannschaftid());
            ps.setString(4, schuetze.getAltersKlasse());
            ps.setString(5, schuetze.getId());

			ps.executeUpdate();

		} catch (SQLException e) {
			throw new RuntimeException("Schütze konnte nicht aktualisiert werden", e);
		}

    }

    /**
     * Alle Schützen einer Mannschaft alphabetisch nach Vorname holen.
     * @param id id der Mannschaft
     * @return Liste der Schützen dieser Mannschaft
     */
    public List<Schuetze> schuetzenVonMannschaft(String id) {

        List<Schuetze> schuetze = new ArrayList<>();

        //nach Vorname und dann Nachname sortiert, passend zur Anzeige "Vorname Nachname"
        String sql = "SELECT * FROM schuetze WHERE mannschaftid=? "
                + "ORDER BY vorname COLLATE NOCASE, nachname COLLATE NOCASE";

        //Abrufen der Werte
		try (Connection con = DBController.getConnection();
				PreparedStatement ps = con.prepareStatement(sql)){

            ps.setString(1, id);
			
			ResultSet rs = ps.executeQuery();
			while (rs.next()) {
                //für jede Zeile ein neues Objekt von Schuetze erzeugen und der Liste hinzufügen
				Schuetze s = new Schuetze(rs.getString(1), rs.getString(2), rs.getString(3), rs.getString(4), rs.getString(5));

                schuetze.add(s);
			}
			
		} catch (SQLException e) {
			throw new RuntimeException("Schützen konnten nicht geladen werden", e);
		}

        return schuetze;
    }

    /**
     * Aktuelle Zuordnung sowie Ergebnisse und Meldung der neuesten Saison entfernen.
     * @param id id des Schützen
     * @return Anzahl der aktualisierten Zeilen
     */
    public int ausMannschaftEntfernen(String id) {
        try (Connection con = DBController.getConnection()) {
            con.setAutoCommit(false);
            try {
                int anzahl;
                try (PreparedStatement ps = con.prepareStatement("UPDATE schuetze SET mannschaftid=NULL WHERE id=?")) {
                    ps.setString(1, id);
                    anzahl = ps.executeUpdate();
                }
                String neueste = "(SELECT id FROM saison ORDER BY name DESC LIMIT 1)";
                try (PreparedStatement ps = con.prepareStatement("DELETE FROM ergebnisse WHERE schuetzeID=? "
                        + "AND wettkampftagID IN (SELECT id FROM wettkampftage WHERE saisonID=" + neueste + ")")) {
                    ps.setString(1, id);
                    ps.executeUpdate();
                }
                try (PreparedStatement ps = con.prepareStatement("DELETE FROM saison_schuetze WHERE schuetzeID=? AND saisonID=" + neueste)) {
                    ps.setString(1, id);
                    ps.executeUpdate();
                }
                con.commit();
                return anzahl;
            } catch (SQLException e) {
                con.rollback();
                throw e;
            }
        } catch (SQLException e) {
            throw new RuntimeException("Schütze konnte nicht aus der Mannschaft entfernt werden", e);
        }
    }

    /**
     * Unbenutzten Schützen endgültig löschen.
     * @param id id des Schützen
     * @return Anzahl der gelöschten Zeilen
     */
    public int delete(String id) {
        String sql = "DELETE FROM schuetze WHERE id=? "
                + "AND NOT EXISTS (SELECT 1 FROM ergebnisse WHERE schuetzeID=?) "
                + "AND NOT EXISTS (SELECT 1 FROM saison_schuetze WHERE schuetzeID=?)";

        //return Statement
        int erg = 0;

        //Löschvorgang
        try(Connection con = DBController.getConnection();
				PreparedStatement ps = con.prepareStatement(sql)){
			ps.setString(1, id);
			ps.setString(2, id);
			ps.setString(3, id);
			erg = ps.executeUpdate();
		} catch (SQLException e) {
			throw new RuntimeException("Schütze konnte nicht gelöscht werden", e);
		}
		
		//wenn erg >0 ist war das Löschen erfolgreich
		return erg;
    }



}
