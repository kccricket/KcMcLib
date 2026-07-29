package net.kccricket.kcmclib.migration;

import java.io.Serial;

public class MigrationException extends RuntimeException {
    @Serial
    private static final long serialVersionUID = 1L;

    public MigrationException(String message, Throwable cause) {
        super(message, cause);
    }
}
