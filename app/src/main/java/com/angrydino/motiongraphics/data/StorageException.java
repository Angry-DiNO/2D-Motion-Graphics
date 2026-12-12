package com.angrydino.motiongraphics.data;

/** Checked failure from project storage, carrying a message safe to show to the user. */
public final class StorageException extends Exception {
    public StorageException(String message) {
        super(message);
    }

    public StorageException(String message, Throwable cause) {
        super(message, cause);
    }
}
