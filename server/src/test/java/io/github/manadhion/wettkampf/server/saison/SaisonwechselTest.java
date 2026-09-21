package io.github.manadhion.wettkampf.server.saison;

import static org.mockito.Mockito.*;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

class SaisonwechselTest {
    @Test
    void leertNurBeiNeuerFolgesaisonDieAktuellenZuordnungen() {
        for (Integer bisher : new Integer[] { null, 2526, 2627, 2728 }) {
            JdbcTemplate jdbc = mock(JdbcTemplate.class);
            when(jdbc.queryForObject("SELECT MAX(name) FROM saison", Integer.class)).thenReturn(bisher);
            new JdbcSaisonRepository(jdbc).anlegen(2627);
            verify(jdbc, times(bisher != null && bisher < 2627 ? 1 : 0))
                    .update("UPDATE schuetze SET mannschaft_id=NULL");
            verify(jdbc).update("UPDATE fachdaten_revision SET version=version+1 WHERE id=TRUE");
        }
    }
}
