package dev.processplatform.run.worker.adapters.in.queue;

/**
 * A mensagem da fila não tem a forma do evento do EventBridge com o envelope
 * do ADR 0032. Ela não é apagada: as reentregas a levam à DLQ.
 */
public class MalformedMessage extends IllegalArgumentException {

  private static final long serialVersionUID = 1L;

  public MalformedMessage(String reason) {
    super(reason);
  }
}
