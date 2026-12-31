package dev.processplatform.assistance.core.domain.model;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

import dev.processplatform.process.graph.domain.model.Graph;

/**
 * O que foi lido para explicar o caminho. O que não veio está ausente, e o
 * motivo fica em {@code unreadable} (sem permissão) ou em {@code unavailable}
 * (não respondeu).
 *
 * @param facts
 *          do mais novo ao mais antigo, como o {@code run} os pagina
 * @param timelineTruncated
 *          sobraram fatos por ler, pelo limite de páginas ou pelo prazo
 * @param tasks
 *          com a execução, as das ativações em espera; sem ela, as abertas do
 *          cartão
 */
public record PathExplanationSources(PathExplanationCard card,
    Optional<PathExplanationRun> run, List<PathExplanationFact> facts,
    boolean timelineTruncated, Optional<Graph> version,
    List<PathExplanationTask> tasks, boolean tasksTruncated,
    List<PathExplanation.Unreadable> unreadable,
    List<PathExplanation.Source> unavailable) {

  public PathExplanationSources {
    Objects.requireNonNull(card, "card");
    Objects.requireNonNull(run, "run");
    facts = List.copyOf(facts);
    Objects.requireNonNull(version, "version");
    tasks = List.copyOf(tasks);
    unreadable = List.copyOf(unreadable);
    unavailable = List.copyOf(unavailable);
  }
}
