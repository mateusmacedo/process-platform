package dev.processplatform.field.check.client;

/**
 * O limite de conferências do {@code activity-worker} estourou. A mensagem é a
 * que o serviço mostra à pessoa no erro de domínio dele.
 */
public final class FieldCheckLimited extends RuntimeException {

  private static final long serialVersionUID = 1L;

  FieldCheckLimited() {
    super("Muitas conferências em pouco tempo. Tente de novo em um minuto.");
  }
}
