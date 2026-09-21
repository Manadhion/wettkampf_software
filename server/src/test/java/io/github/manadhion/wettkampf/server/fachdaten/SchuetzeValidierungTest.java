package io.github.manadhion.wettkampf.server.fachdaten;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;

import org.junit.jupiter.api.Test;

import jakarta.validation.Validation;

class SchuetzeValidierungTest {
    @Test
    void erlaubtStammdatenOhneAktuelleMannschaft() {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var schuetze = new FachdatenModelle.Schuetze(UUID.randomUUID(), "Max", "Muster",
                    null, UUID.randomUUID());
            assertTrue(factory.getValidator().validate(schuetze).isEmpty());
        }
    }
}
