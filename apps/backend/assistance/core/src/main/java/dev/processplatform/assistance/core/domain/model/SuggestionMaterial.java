package dev.processplatform.assistance.core.domain.model;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

import dev.processplatform.process.graph.domain.model.Graph;

/**
 * O que vai ao modelo e serve à conferência da resposta: o texto da pessoa, as
 * respostas dela e o recorte do desenho. Sai da tabela no desfecho.
 *
 * @param sources
 *          as fontes da tarefa e do cartão, só no {@code fillField}
 * @param target
 *          o campo a preencher, só no {@code fillField}
 * @param omitted
 *          quantos dados ficaram de fora, só no {@code fillField}
 */
public record SuggestionMaterial(String text, List<GivenAnswer> answers,
    Graph design, List<FillSource> sources, Optional<FillTarget> target,
    int omitted) {

  public SuggestionMaterial {
    Objects.requireNonNull(text, "text");
    Objects.requireNonNull(design, "design");
    answers = List.copyOf(answers);
    sources = List.copyOf(sources);
    Objects.requireNonNull(target, "target");
  }

  public SuggestionMaterial(String text, List<GivenAnswer> answers,
      Graph design) {
    this(text, answers, design, List.of(), Optional.empty(), 0);
  }

  public SuggestionMaterial(String text, List<GivenAnswer> answers,
      Graph design, List<FillSource> sources, Optional<FillTarget> target) {
    this(text, answers, design, sources, target, 0);
  }
}
