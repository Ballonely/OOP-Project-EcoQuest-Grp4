package com.ecoquest.data;

import java.io.IOException;

/** A save file was read but one of its lines is damaged or was edited by hand. */
public final class CorruptDataException extends IOException {
    private static final long serialVersionUID = 1L;

    private final int lineNumber;

    public CorruptDataException(String fileDescription, int lineNumber, Throwable cause) {
        super("Invalid " + fileDescription + " entry at line " + lineNumber + ".", cause);
        this.lineNumber = lineNumber;
    }

    public CorruptDataException(String fileDescription, int lineNumber) {
        this(fileDescription, lineNumber, null);
    }

    /** The 1-based line of the file that could not be read. */
    public int getLineNumber() {
        return lineNumber;
    }
}
