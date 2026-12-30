package dev.processplatform.rest.errors;

/**
 * A consulta ao {@code access} que não deu as permissões: o status e o
 * {@code code} que o serviço responde, e o motivo que só o log leva.
 */
public class AccessRefused extends RuntimeException {

  private final int status;
  private final String code;
  private final String reason;

  AccessRefused(int status, String code, String message, String reason,
      Throwable cause) {
    super(message, cause);
    this.status = status;
    this.code = code;
    this.reason = reason;
  }

  public int status() {
    return status;
  }

  public String code() {
    return code;
  }

  public String reason() {
    return reason;
  }
}
