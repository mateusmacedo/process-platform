package dev.processplatform.run.core.domain.model;

/**
 * No que deu uma mensagem consumida pelo worker: entregue a uma espera, com a
 * carga inteira ({@code delivered}) ou com campo que não bate com a estrutura
 * declarada ({@code mismatched}); com mais de uma espera, e ninguém a recebe
 * ({@code ambiguous}); ou sem espera ({@code not_waiting}).
 */
public enum MessageResult {
  DELIVERED("delivered"),
  MISMATCHED("mismatched"),
  AMBIGUOUS("ambiguous"),
  NOT_WAITING("not_waiting");

  private final String value;

  MessageResult(String value) {
    this.value = value;
  }

  public static MessageResult of(MessageVerdict verdict) {
    return switch (verdict) {
      case MessageVerdict.Accepted(var mismatched) -> mismatched.isEmpty()
          ? DELIVERED
          : MISMATCHED;
      case MessageVerdict.Rejected rejected -> NOT_WAITING;
    };
  }

  public String value() {
    return value;
  }

  /** Se uma espera recebeu a mensagem. */
  public boolean received() {
    return this == DELIVERED || this == MISMATCHED;
  }
}
