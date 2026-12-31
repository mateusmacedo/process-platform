package dev.processplatform.assistance.core.domain.model;

import java.util.Objects;

/**
 * Um texto que pode sustentar o valor sugerido. O trecho usado é pedaço de um
 * deles ou do texto da pessoa.
 */
public record FillSource(String sourceId, Kind kind, String label,
    String text) {

  /** A ordem é a de entrada das fontes no contexto. */
  public enum Kind {
    TASK,
    PROCESS,
    CARD
  }

  public FillSource {
    Objects.requireNonNull(sourceId, "sourceId");
    Objects.requireNonNull(kind, "kind");
    Objects.requireNonNull(label, "label");
    Objects.requireNonNull(text, "text");
  }
}
