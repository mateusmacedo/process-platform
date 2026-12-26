package dev.processplatform.run.worker.adapters.in.engine;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import org.slf4j.Logger;

import dev.processplatform.process.graph.domain.model.RunOpenStep;
import dev.processplatform.process.graph.domain.model.StepCandidate;
import dev.processplatform.process.graph.domain.model.StepCandidates;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.AssigneeView;

/**
 * Os candidatos da etapa aberta na forma que o workflow projeta, e o aviso da
 * tarefa que abre sem nenhum.
 */
final class CandidateViews {

  private static final List<StepCandidate> ONLY_THE_CARD = List
      .of(StepCandidate.CARD_ASSIGNEE);

  private CandidateViews() {
  }

  /**
   * A tarefa aberta para os candidatos, no lugar do responsável. O do cartão
   * vira a pessoa dele e sai da lista no cartão sem responsável: se era o
   * único, a lista vai vazia, e a tarefa é de ninguém. Sem {@code candidates},
   * que a etapa pode não usar, a tarefa fica como estava.
   */
  static EffectView.StepOpened offered(EffectView.StepOpened opened,
      StepCandidates candidates, String cardAssignee) {
    if (candidates == null) {
      return opened;
    }
    return offeredTo(opened, resolved(candidates, cardAssignee));
  }

  /** A tarefa aberta para os candidatos já resolvidos. */
  static EffectView.StepOpened offeredTo(EffectView.StepOpened opened,
      List<AssigneeView> candidates) {
    return new EffectView.StepOpened(opened.activation(), opened.step(),
        opened.stepName(), opened.form(), null, opened.dueAt(), candidates);
  }

  /** Uma linha por tarefa que abre para ninguém, com o motivo. */
  static void report(Logger log, String runId, RunOpenStep step,
      EffectView.StepOpened opened) {
    if (opened.candidates() == null || !opened.candidates().isEmpty()) {
      return;
    }
    String reason = reasonOf(step);
    log.warn("Tarefa sem candidato run={} ativação={} etapa={} motivo={}",
        runId, opened.activation(), opened.step(), reason);
  }

  /**
   * NOTE: {@code no_candidate} é a tarefa que a migração traz já sem
   * candidato, a versão publicada sem um que sirva ou a que não achou ninguém
   * no diretório, com o motivo de cada um em {@link CandidateDirectory}.
   */
  private static String reasonOf(RunOpenStep step) {
    boolean onlyTheCard = step.candidates() != null
        && ONLY_THE_CARD.equals(step.candidates().all());
    return onlyTheCard ? "card_without_assignee" : "no_candidate";
  }

  private static List<AssigneeView> resolved(StepCandidates candidates,
      String cardAssignee) {
    Set<AssigneeView> resolved = new LinkedHashSet<>();
    for (StepCandidate candidate : candidates.all()) {
      if (candidate.kind() != StepCandidate.Kind.CARD_ASSIGNEE) {
        resolved.add(
            new AssigneeView(candidate.kind().value(), candidate.id()));
      } else if (cardAssignee != null) {
        resolved.add(new AssigneeView(StepCandidate.Kind.PERSON.value(),
            cardAssignee));
      }
    }
    return List.copyOf(resolved);
  }
}
