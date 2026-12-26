package dev.processplatform.board.core.domain.model;

import java.util.Objects;
import java.util.Optional;

/**
 * Um Início do nível de cima de uma versão publicada (BPMN 10.4.2): o sem
 * gatilho, por onde a pessoa e a coluna começam, ou o que um evento dispara,
 * com o id da definição dele. {@code eventName} é o nome da mensagem ou do
 * sinal, e falta no tempo e no Início sem gatilho.
 */
public record ProcessStart(String nodeId, String name, Kind kind,
    Optional<String> definitionId, Optional<String> eventName) {

  /** O evento do Início, com o nome que o contrato da execução usa. */
  public enum Kind {
    NONE("none"),
    TIMER("timer"),
    SIGNAL("signal"),
    MESSAGE("message");

    private final String value;

    Kind(String value) {
      this.value = value;
    }

    public String value() {
      return value;
    }

    public static Optional<Kind> of(String value) {
      for (Kind kind : values()) {
        if (kind.value.equals(value)) {
          return Optional.of(kind);
        }
      }
      return Optional.empty();
    }
  }

  public ProcessStart {
    Objects.requireNonNull(nodeId, "nodeId");
    Objects.requireNonNull(name, "name");
    Objects.requireNonNull(kind, "kind");
    Objects.requireNonNull(definitionId, "definitionId");
    Objects.requireNonNull(eventName, "eventName");
    if ((kind == Kind.NONE) != definitionId.isEmpty()) {
      throw new IllegalArgumentException(
          "só o Início por evento tem a definição do evento");
    }
  }

  /** O Início sem gatilho. */
  public static ProcessStart plain(String nodeId, String name) {
    return new ProcessStart(nodeId, name, Kind.NONE, Optional.empty(),
        Optional.empty());
  }

  public boolean isPlain() {
    return kind == Kind.NONE;
  }

  /** O nome da mensagem que o dispara, vazio nos outros Inícios. */
  public Optional<String> messageName() {
    return kind == Kind.MESSAGE ? eventName : Optional.empty();
  }
}
