package dev.processplatform.run.core.domain.model;

import java.util.List;

/**
 * Os candidatos com que a tarefa abre. Vazio quer dizer ninguém: a tarefa
 * abre assim mesmo, à espera de alguém ser indicado. A tarefa que não usa
 * candidatos não tem este valor, e nela vale o responsável.
 */
public record TaskCandidates(List<TaskCandidate> all) {

  public TaskCandidates {
    all = List.copyOf(all);
  }
}
