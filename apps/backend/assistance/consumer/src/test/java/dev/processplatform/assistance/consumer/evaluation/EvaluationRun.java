package dev.processplatform.assistance.consumer.evaluation;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.EnumSet;

import dev.processplatform.assistance.consumer.adapters.in.tool.ObservedSuggestionTools;
import dev.processplatform.assistance.consumer.config.EvaluationWiring;
import dev.processplatform.assistance.core.application.service.AnswerSuggestion;
import dev.processplatform.assistance.core.application.service.InMemoryAssistance;
import dev.processplatform.assistance.core.application.service.InMemoryClosures;
import dev.processplatform.assistance.core.application.service.InMemoryOpenRequests;
import dev.processplatform.assistance.core.domain.model.AnswerLimits;
import dev.processplatform.assistance.core.domain.model.AssistancePermission;
import dev.processplatform.assistance.core.domain.model.AssistanceSettings;
import dev.processplatform.assistance.core.domain.model.MemberAccess;
import dev.processplatform.assistance.core.domain.model.PersonId;
import dev.processplatform.assistance.core.domain.model.Suggestion;
import dev.processplatform.assistance.core.domain.model.SuggestionReport;
import dev.processplatform.assistance.core.domain.model.WorkspaceId;
import dev.processplatform.assistance.core.domain.port.out.MemberPermissions;
import dev.processplatform.assistance.core.domain.port.out.SpendReservations;
import dev.processplatform.inference.domain.model.InferenceProvider;
import dev.processplatform.inference.domain.model.InferenceUsage;
import dev.processplatform.inference.domain.port.out.TurnInference;
import dev.processplatform.process.cel.CelExpressionEngine;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;
import io.opentelemetry.context.Context;
import io.smallrye.mutiny.Uni;

/**
 * Responde um caso pelo caso de uso da aplicação, com as ferramentas, o laço e a
 * conferência de verdade. O que muda é a inferência e quem reserva o gasto.
 */
final class EvaluationRun {

  private static final WorkspaceId WORKSPACE = new WorkspaceId("w-evaluation");
  private static final PersonId PERSON = new PersonId("p-evaluation");
  private static final Duration LONGEST_ANSWER = Duration.ofMinutes(5);
  private static final ExpressionEngine DIALECT = new CelExpressionEngine();

  private EvaluationRun() {
  }

  /**
   * @param parts
   *          quantas partes a conferência aceitou
   */
  record Answer(EvaluationOutcome outcome, long parts, InferenceUsage usage) {
  }

  static Answer answer(EvaluationCase evaluated, InferenceProvider provider,
      TurnInference inference, SpendReservations reservations,
      AnswerLimits limits) {
    Clock clock = Clock.systemUTC();
    Instant now = clock.instant();
    InMemoryAssistance store = new InMemoryAssistance();
    store.seed(AssistanceSettings.untouched(WORKSPACE).change(true, provider,
        0, PERSON, now.minus(Duration.ofHours(1))));
    Suggestion pending = evaluated.pending(WORKSPACE, PERSON, now);
    store.seed(pending);
    CaseProgress progress = new CaseProgress();
    AnswerSuggestion.Stores stores = new AnswerSuggestion.Stores(store, store,
        progress, store, reservations, new InMemoryOpenRequests(),
        new InMemoryClosures());
    AnswerSuggestion answering = new AnswerSuggestion(stores, everything(),
        inference,
        new ObservedSuggestionTools(limits, clock, EvaluationWiring.metrics(),
            Context.current(), DIALECT),
        limits, clock, DIALECT);
    SuggestionReport report = answering
        .execute(new AnswerSuggestion.Command(WORKSPACE, pending.id()))
        .await().atMost(LONGEST_ANSWER);
    Suggestion answered = store.find(WORKSPACE, pending.id()).await()
        .atMost(LONGEST_ANSWER);
    return new Answer(EvaluationOutcome.of(answered, progress.accepted()),
        progress.accepted().size(), report.usage());
  }

  private static MemberPermissions everything() {
    return (workspace, person) -> Uni.createFrom().item(
        new MemberAccess.Granted(EnumSet.allOf(AssistancePermission.class)));
  }
}
