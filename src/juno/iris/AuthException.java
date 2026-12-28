package juno.iris;

/** Credenciais recusadas. Repetir a tentativa faz a Iris bloquear o IP. */
public final class AuthException extends RuntimeException {
    private static final long serialVersionUID = 1L;

    AuthException(String reason) {
        super("Login recusado pela Iris: " + reason);
    }
}
