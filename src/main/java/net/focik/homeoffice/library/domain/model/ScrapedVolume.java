package net.focik.homeoffice.library.domain.model;

/** Tom ze strony cyklu w źródle: adres jego strony i odczytane dane. */
public record ScrapedVolume(String url, Book book) {
}
