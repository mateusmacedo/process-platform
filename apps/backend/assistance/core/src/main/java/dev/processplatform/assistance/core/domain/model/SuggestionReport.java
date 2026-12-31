package dev.processplatform.assistance.core.domain.model;

import java.time.Duration;
import java.util.List;
import java.util.Objects;

import dev.processplatform.inference.domain.model.InferenceProvider;
import dev.processplatform.inference.domain.model.InferenceUsage;

/**
 * O que aconteceu com uma sugestão, para o log e as medidas de quem a
 * responde. Não leva nada do que a pessoa escreveu nem do que o modelo propôs.
 *
 * <p>
 * NOTE: {@code retriedAfter} traz o motivo de cada tentativa que não serviu e
 * foi repetida, e {@code provider} é nulo quando nenhuma chamada foi feita.
 * {@code loop} é {@link LoopSummary#NONE} quando nenhum laço rodou.
 * {@code stage} é a etapa em que a execução parou, ou a gravada quando ela não
 * chegou a responder, e {@code tool} é nulo fora de
 * {@link SuggestionStage#CONSULTING}.
 */
public record SuggestionReport(SuggestionId id, WorkspaceId workspace,
    SuggestionIntent intent, long draftRevision, String outcome,
    InferenceProvider provider, InferenceUsage usage, int attempts,
    List<SuggestionFailure> retriedAfter, Duration elapsed,
    int bypassedApprovals, int changedSteps, int unguaranteedData,
    LoopSummary loop, long overrunMicros, SuggestionStage stage, String tool) {

  /** Outra execução já está com a sugestão, ou a encerrou no mesmo instante. */
  public static final String IN_PROGRESS = "in_progress";
  /** Ela já tinha um desfecho: a mensagem chegou de novo ou foi cancelada. */
  public static final String ALREADY_CONCLUDED = "already_concluded";

  public SuggestionReport {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(workspace, "workspace");
    Objects.requireNonNull(outcome, "outcome");
    Objects.requireNonNull(usage, "usage");
    Objects.requireNonNull(loop, "loop");
    Objects.requireNonNull(stage, "stage");
    retriedAfter = List.copyOf(retriedAfter);
  }
}
