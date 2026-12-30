package dev.processplatform.assistance.core.application.service;

import java.time.Clock;
import java.util.Objects;

import dev.processplatform.assistance.core.AssistanceError;
import dev.processplatform.assistance.core.domain.model.StopReport;
import dev.processplatform.assistance.core.domain.model.Suggestion;
import dev.processplatform.assistance.core.domain.model.SuggestionId;
import dev.processplatform.assistance.core.domain.model.WorkspaceGrants;
import dev.processplatform.assistance.core.domain.model.WorkspaceId;
import dev.processplatform.assistance.core.domain.port.out.Grants;
import dev.processplatform.assistance.core.domain.port.out.SettingsStore;
import dev.processplatform.assistance.core.domain.port.out.SuggestionStops;
import dev.processplatform.assistance.core.domain.port.out.Suggestions;
import io.smallrye.mutiny.Uni;

/**
 * Pede que a sugestão em andamento pare e fique com o que já tem, a pedido de
 * quem a pediu ou de quem pode cancelar a de outra pessoa.
 *
 * <p>
 * NOTE: vale também com a chave do espaço desligada, como o cancelamento.
 */
public final class StopSuggestion {

  public record Command(WorkspaceId workspace, SuggestionId suggestion) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(suggestion, "suggestion");
    }
  }

  private final Grants grants;
  private final SettingsStore settings;
  private final Suggestions suggestions;
  private final SuggestionStops stops;
  private final Clock clock;

  public StopSuggestion(Grants grants, SettingsStore settings,
      Suggestions suggestions, SuggestionStops stops, Clock clock) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.settings = Objects.requireNonNull(settings, "settings");
    this.suggestions = Objects.requireNonNull(suggestions, "suggestions");
    this.stops = Objects.requireNonNull(stops, "stops");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  public Uni<StopReport> execute(Command command) {
    return grants.in(command.workspace())
        .flatMap(granted -> find(command)
            .invoke(found -> found.requireCancellableBy(granted))
            .flatMap(found -> found.isAwaitedAt(clock.instant())
                ? stop(command, found, granted)
                : unchanged(found)));
  }

  private Uni<StopReport> stop(Command command, Suggestion found,
      WorkspaceGrants granted) {
    return stops.requestStop(command.workspace(), command.suggestion())
        .flatMap(written -> written.booleanValue()
            ? Uni.createFrom().item(new StopReport(found, granted.person()))
            : find(command).flatMap(this::unchanged));
  }

  private Uni<Suggestion> find(Command command) {
    return suggestions.find(command.workspace(), command.suggestion())
        .onItem().ifNull().failWith(AssistanceError::notFound);
  }

  private Uni<StopReport> unchanged(Suggestion suggestion) {
    return settings.of(suggestion.workspace())
        .map(current -> suggestion.seenAt(clock.instant(), current))
        .map(seen -> new StopReport(seen, null));
  }
}
