package dev.processplatform.assistance.core.domain.model;

import java.util.List;
import java.util.Objects;

import dev.processplatform.process.graph.domain.model.Graph;

/**
 * O que vai ao modelo e serve à conferência da resposta: o texto da pessoa, as
 * respostas dela e o recorte do desenho. Sai da tabela no desfecho.
 */
public record SuggestionMaterial(String text, List<GivenAnswer> answers,
    Graph design) {

  public SuggestionMaterial {
    Objects.requireNonNull(text, "text");
    Objects.requireNonNull(design, "design");
    answers = List.copyOf(answers);
  }
}
