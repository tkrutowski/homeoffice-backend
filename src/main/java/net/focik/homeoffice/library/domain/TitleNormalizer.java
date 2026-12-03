package net.focik.homeoffice.library.domain;

import java.text.Normalizer;
import java.util.Locale;

/** Tytuł do porównań: małe litery, ujednolicone cudzysłowy / myślniki / spacje. */
final class TitleNormalizer {

    private TitleNormalizer() {
    }

    static String normalize(String text) {
        if (text == null || text.isEmpty()) {
            return "";
        }
        return Normalizer.normalize(text.toLowerCase(Locale.ROOT), Normalizer.Form.NFC)
                .replace("’", "'")
                .replace("‘", "'")
                .replace("´", "'")
                .replace("`", "'")
                .replace("”", "\"")
                .replace("“", "\"")
                .replace("„", "\"")
                .replace("‟", "\"")
                .replace("–", "-")
                .replace("—", "-")
                .replace("−", "-")
                .replaceAll("\\s+", " ")
                .trim();
    }
}
