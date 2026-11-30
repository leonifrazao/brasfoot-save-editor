package br.com.saveeditor.brasfoot.domain.exceptions;

/** The save was read from disk but could not be decoded. */
public final class UnreadableSaveException extends IllegalArgumentException {
    public UnreadableSaveException(String message, Throwable cause) {
        super(message, cause);
    }
}
