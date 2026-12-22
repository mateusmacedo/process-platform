package dev.processplatform.run.core.domain.model;

import java.util.Objects;

/** O desfecho nomeado que o processo declara no Fim a que a execução chegou. */
public record Outcome(Kind kind, String label) {

  public enum Kind {
    COMPLETED("completed"),
    REJECTED("rejected"),
    CANCELLED("cancelled"),
    EXPIRED("expired"),
    OTHER("other");

    private final String value;

    Kind(String value) {
      this.value = value;
    }

    public String value() {
      return value;
    }
  }

  public Outcome {
    Objects.requireNonNull(kind, "kind");
    Texts.require(label, "o nome do desfecho");
  }
}
