package dev.processplatform.assistance.core.application.service;

import static dev.processplatform.assistance.core.support.TestAwait.awaitResult;

import dev.processplatform.assistance.core.domain.model.AnswerLimits;
import dev.processplatform.assistance.core.domain.model.Suggestion;
import dev.processplatform.assistance.core.domain.model.SuggestionId;
import dev.processplatform.assistance.core.domain.model.SuggestionReport;
import dev.processplatform.assistance.core.domain.port.out.Suggestions;

/** A resposta de uma sugestão montada sobre os dublês das portas. */
final class AnswerBench {

  final Scenario scenario = new Scenario();
  final ScriptedTurns model = new ScriptedTurns();
  final InMemoryProgress progress = new InMemoryProgress(scenario.store);
  final InMemoryReservations reservations = new InMemoryReservations(
      scenario.store);
  final FakePermissions permissions = new FakePermissions();
  AnswerLimits limits = AnswerFixtures.limits();
  FakeTools tools = new FakeTools(limits, scenario.clock);

  void limitedTo(AnswerLimits changed) {
    limits = changed;
    tools = new FakeTools(limits, scenario.clock);
  }

  AnswerSuggestion useCase(Suggestions suggestions) {
    var stores = new AnswerSuggestion.Stores(scenario.store, suggestions,
        progress, scenario.store, reservations, scenario.openRequests,
        scenario.closures);
    return new AnswerSuggestion(stores, permissions, model, tools, limits,
        scenario.clock);
  }

  SuggestionReport answer(SuggestionId id) {
    return awaitResult(useCase(scenario.store).execute(command(id)));
  }

  Suggestion stored(Suggestion suggestion) {
    return scenario.store.stored(Scenario.WORKSPACE, suggestion.id());
  }

  static AnswerSuggestion.Command command(SuggestionId id) {
    return new AnswerSuggestion.Command(Scenario.WORKSPACE, id);
  }
}
