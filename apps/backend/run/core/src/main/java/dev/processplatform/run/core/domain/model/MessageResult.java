package dev.processplatform.run.core.domain.model;

import dev.processplatform.process.graph.domain.model.CorrelationResult;

/**
 * No que deu uma mensagem consumida pelo worker: entregue a uma ou a várias
 * esperas, com a carga inteira ({@code delivered}) ou com campo que não bate
 * com a estrutura declarada de alguma ({@code mismatched}); recebida por um
 * Início, que abre uma execução com ela ({@code started}); de volta da fila
 * depois de as escolhidas ou o Início já a terem recebido ({@code repeated});
 * guardada até alguém a esperar ({@code retained}); com mais de uma espera que
 * serve, e ninguém a recebe ({@code ambiguous}); com outro valor numa chave de
 * correlação que a execução já tem ({@code correlation_mismatch}); sem o valor
 * de uma chave que ela deveria levar ({@code key_not_extracted}); ou sem
 * espera ({@code not_waiting}).
 */
public enum MessageResult {
  DELIVERED("delivered"),
  MISMATCHED("mismatched"),
  STARTED("started"),
  REPEATED("repeated"),
  RETAINED("retained"),
  AMBIGUOUS("ambiguous"),
  CORRELATION_MISMATCH("correlation_mismatch"),
  KEY_NOT_EXTRACTED("key_not_extracted"),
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
      case MessageVerdict.Rejected(var reason) -> of(reason);
    };
  }

  private static MessageResult of(MessageVerdict.Rejected.Reason reason) {
    return switch (reason) {
      case RUN_CLOSED, ACTIVATION_NOT_WAITING -> NOT_WAITING;
      case CORRELATION_MISMATCH -> CORRELATION_MISMATCH;
      case KEY_NOT_EXTRACTED -> KEY_NOT_EXTRACTED;
    };
  }

  /** No que deu a escolha entre as esperas, quando ela não achou uma só. */
  public static MessageResult of(CorrelationResult choice) {
    return switch (choice) {
      case MATCHED, WILDCARD, BY_NAME -> DELIVERED;
      case UNMATCHED, KEY_WITHOUT_VALUE -> NOT_WAITING;
      case MISMATCHED -> CORRELATION_MISMATCH;
      case KEY_NOT_EXTRACTED -> KEY_NOT_EXTRACTED;
      case AMBIGUOUS -> AMBIGUOUS;
    };
  }

  public String value() {
    return value;
  }

  /** Se uma espera ou um Início recebeu a mensagem. */
  public boolean received() {
    return this == DELIVERED || this == MISMATCHED || this == STARTED;
  }

  /** A mensagem não achou o destino certo, e alguém precisa olhar. */
  public boolean needsAttention() {
    return this == AMBIGUOUS || this == CORRELATION_MISMATCH
        || this == KEY_NOT_EXTRACTED;
  }
}
