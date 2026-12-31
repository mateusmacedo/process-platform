package dev.processplatform.assistance.core.domain.model;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * O cartão da tarefa como o {@code board} o devolve a quem pede: título,
 * descrição e campos. Comentário, anexo, checklist, relação e atividade ficam de
 * fora.
 */
public record FillCard(String cardId, String title,
    Optional<String> description, List<LabelledValue> fields) {

  public FillCard {
    Objects.requireNonNull(cardId, "cardId");
    Objects.requireNonNull(title, "title");
    Objects.requireNonNull(description, "description");
    fields = List.copyOf(fields);
  }
}
