package dev.processplatform.process.graph.domain.model;

import java.util.List;
import java.util.Objects;

/**
 * Os candidatos da tarefa humana ou da aprovação: a tarefa abre para a união
 * deles, e quem a assumir primeiro fica com ela.
 *
 * <p>
 * NOTE: vazio quer dizer ninguém. A etapa que não usa candidatos não tem este
 * valor ({@code null}), e nela vale o responsável
 * ({@link RunStep#assignee()}).
 */
public record StepCandidates(List<StepCandidate> all) {

  public StepCandidates {
    all = List.copyOf(all);
  }

  /** Algum deles só se conhece na execução, perguntando ao diretório. */
  public boolean needDirectory() {
    return !all.stream().allMatch(StepCandidate::hasFixedId);
  }

  /** Os que servem, na ordem do desenho e sem repetição. */
  public static StepCandidates of(List<Candidate> written) {
    return new StepCandidates(written.stream().map(Candidate::interpreted)
        .filter(Objects::nonNull).distinct().toList());
  }
}
