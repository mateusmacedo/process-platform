package dev.processplatform.board.core.domain.model;

import java.util.Objects;

/**
 * O que uma ocorrência pede ao quadro: o cartão com esse título, na coluna do
 * vínculo por evento que a esperava, e a execução {@code run}, que o
 * {@code run} já escolheu.
 */
public record EventStartRequest(BoardId board, BindingKey key,
    int bindingVersion, RunId run, String title,
    EventOccurrence occurrence) {

  public EventStartRequest {
    Objects.requireNonNull(board, "board");
    Objects.requireNonNull(key, "key");
    Objects.requireNonNull(run, "run");
    Objects.requireNonNull(title, "title");
    Objects.requireNonNull(occurrence, "occurrence");
  }
}
