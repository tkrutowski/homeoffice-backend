package net.focik.homeoffice.library.domain.exception;

import net.focik.homeoffice.library.domain.model.Author;
import net.focik.homeoffice.utils.exceptions.ObjectAlreadyExistException;

public class AuthorAlreadyExistException extends ObjectAlreadyExistException {
    public AuthorAlreadyExistException(Author author) {
        super(("Taki autor już jest: " + (author.getFirstName() == null ? "" : author.getFirstName()) + " "
                + author.getLastName()).replaceAll("\\s+", " ").trim());
    }
}
