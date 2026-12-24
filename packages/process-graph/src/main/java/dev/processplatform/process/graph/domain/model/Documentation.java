package dev.processplatform.process.graph.domain.model;

import java.util.Objects;

/**
 * Um texto de documentação de um elemento do BPMN, com o formato dele
 * ({@code Documentation} do BaseElement).
 */
public record Documentation(String text, String textFormat) {

  /** O formato do texto que não declara um. */
  public static final String PLAIN_TEXT = "text/plain";

  public Documentation {
    Objects.requireNonNull(text, "text");
    textFormat = textFormat == null ? PLAIN_TEXT : textFormat;
  }
}
