package dev.processplatform.assistance.core;

/**
 * O que se ia gravar não cabe no armazenamento. É erro do serviço, e não da
 * pessoa, e por isso fica fora do {@link AssistanceError}.
 */
public final class RecordTooLarge extends RuntimeException {

  private static final long serialVersionUID = 1L;

  public RecordTooLarge(String message) {
    super(message);
  }
}
