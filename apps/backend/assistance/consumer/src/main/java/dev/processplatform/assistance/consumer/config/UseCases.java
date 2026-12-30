package dev.processplatform.assistance.consumer.config;

import java.time.Clock;
import java.time.Duration;
import java.util.EnumMap;
import java.util.Map;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Produces;

import org.eclipse.microprofile.config.inject.ConfigProperty;

import dev.processplatform.assistance.consumer.adapters.out.inference.TestConversations;
import dev.processplatform.assistance.core.application.service.AnswerSuggestion;
import dev.processplatform.assistance.core.application.service.CloseWorkspaceSuggestions;
import dev.processplatform.assistance.core.domain.model.AnswerLimits;
import dev.processplatform.assistance.core.domain.port.out.OpenRequestStore;
import dev.processplatform.assistance.core.domain.port.out.PendingSuggestions;
import dev.processplatform.assistance.core.domain.port.out.SettingsStore;
import dev.processplatform.assistance.core.domain.port.out.SpendReservations;
import dev.processplatform.assistance.core.domain.port.out.Spending;
import dev.processplatform.assistance.core.domain.port.out.SuggestionProgress;
import dev.processplatform.assistance.core.domain.port.out.Suggestions;
import dev.processplatform.assistance.core.domain.port.out.WorkspaceClosures;
import dev.processplatform.assistance.persistence.SpendLimit;
import dev.processplatform.assistance.persistence.TableName;
import dev.processplatform.inference.DeterministicTurnInference;
import dev.processplatform.inference.TurnInferenceByProvider;
import dev.processplatform.inference.domain.model.InferenceProvider;
import dev.processplatform.inference.domain.model.LoopLimits;
import dev.processplatform.inference.domain.port.out.TurnInference;

/** Monta os casos de uso e os limites do consumidor. */
public class UseCases {

  private static final long TEST_TURN_CEILING_MICROS = 1_000;

  private static final AnswerLimits LIMITS = new AnswerLimits(2,
      Duration.ofSeconds(45), Duration.ofSeconds(1), 4_000,
      new LoopLimits(70, 8, 60, 3, Duration.ofSeconds(2)), 8_000, 60_000,
      Duration.ofSeconds(2));

  // INVARIANT: nenhum adaptador é ligado sem o corte no prazo da volta.
  static TurnInference withDeadline(TurnInference adapter) {
    Map<InferenceProvider, TurnInference> adapters = new EnumMap<>(
        InferenceProvider.class);
    for (InferenceProvider provider : InferenceProvider.values()) {
      adapters.put(provider, adapter);
    }
    return new TurnInferenceByProvider(adapters);
  }

  @Produces
  Clock clock() {
    return Clock.systemUTC();
  }

  @Produces
  AnswerLimits limits() {
    return LIMITS;
  }

  @Produces
  TableName tableName(
      @ConfigProperty(name = "assistance.table-name") String name) {
    return new TableName(name);
  }

  @Produces
  SpendLimit spendLimit(
      @ConfigProperty(
          name = "processplatform.assistance.monthly-limit-micros") long micros) {
    return new SpendLimit(micros);
  }

  @Produces
  @ApplicationScoped
  TurnInference inference() {
    return withDeadline(new DeterministicTurnInference(TestConversations.all(),
        TEST_TURN_CEILING_MICROS));
  }

  @Produces
  AnswerSuggestion.Stores answerStores(SettingsStore settings,
      Suggestions suggestions, SuggestionProgress progress, Spending spending,
      SpendReservations reservations, OpenRequestStore openRequests,
      WorkspaceClosures closures) {
    return new AnswerSuggestion.Stores(settings, suggestions, progress,
        spending, reservations, openRequests, closures);
  }

  @Produces
  @ApplicationScoped
  CloseWorkspaceSuggestions closeWorkspaceSuggestions(
      WorkspaceClosures closures, PendingSuggestions pending,
      Suggestions suggestions) {
    return new CloseWorkspaceSuggestions(closures, pending, suggestions);
  }
}
