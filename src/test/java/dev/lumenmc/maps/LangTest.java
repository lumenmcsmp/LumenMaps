package dev.lumenmc.maps;

import static org.junit.jupiter.api.Assertions.*;

import dev.lumenmc.maps.core.Result;
import org.junit.jupiter.api.Test;

class LangTest {
    @Test
    void spanishVariantsGetSpanishAndEverythingElseEnglish() {
        assertEquals("es_ar", Lang.fileFor("es_ar"));
        assertEquals("es_ar", Lang.fileFor("ES_MX"));
        assertEquals("en_us", Lang.fileFor("en_gb"));
        assertEquals("en_us", Lang.fileFor(null));
    }

    @Test
    void bothLangFilesHaveTheSameKeysAndPlaceholders() {
        var en = Lang.load("en_us");
        var es = Lang.load("es_ar");
        assertFalse(en.isEmpty());
        assertEquals(en.keySet(), es.keySet());
        for (String k : en.keySet()) {
            for (String ph : new String[]{"%1$d", "%2$d", "%3$d", "%1$s", "%2$s", "%s", "%d"}) {
                assertEquals(en.get(k).contains(ph), es.get(k).contains(ph), "placeholder " + ph + " in " + k);
            }
        }
    }

    @Test
    void clientSideTextsOnlyUseWhatTheGameCanFormat() {
        // Component.translatable only understands %s; %d would show the raw key text on screen
        for (String lang : new String[]{"en_us", "es_ar"}) {
            Lang.load(lang).forEach((k, v) -> {
                if (k.startsWith("lumenmaps.screen.")) assertFalse(v.matches("(?s).*%(\\d+\\$)?d.*"), k + ": " + v);
            });
        }
    }

    @Test
    void everyResultHasAMessage() {
        for (Result r : Result.values()) {
            if (r == Result.OK) continue;
            assertNotEquals(r.langKey(), Lang.tr("en_us", r.langKey(), 1, 2), r.name());
            assertNotEquals(r.langKey(), Lang.tr("es_ar", r.langKey(), 1, 2), r.name());
        }
        assertEquals("Image 2,3", Lang.tr("en_us", "lumenmaps.item.name", 2, 3));
        assertEquals("Imagen 2,3", Lang.tr("es_ar", "lumenmaps.item.name", 2, 3));
    }
}
