package dev.processplatform.assistance.core.application.service;

import java.time.Clock;
import java.util.Objects;

import dev.processplatform.assistance.core.AssistanceError;
import dev.processplatform.assistance.core.domain.model.AssistanceSettings;
import dev.processplatform.assistance.core.domain.model.Suggestion;
import dev.processplatform.assistance.core.domain.model.SuggestionId;
import dev.processplatform.assistance.core.domain.model.WorkspaceGrants;
import dev.processplatform.assistance.core.domain.model.WorkspaceId;
import dev.processplatform.assistance.core.domain.port.out.Grants;
import dev.processplatform.assistance.core.domain.port.out.SettingsStore;
import dev.processplatform.assistance.core.domain.port.out.Suggestions;
import io.smallrye.mutiny.Uni;

/**
 * Lê uma sugestão como ela está agora, com a chave do espaço ainda ligada e a
 * permissão da intenção ainda valendo. Além de quem pediu, só a lê quem tem
 * {@code suggestions:read}.
 */
public final class ReadSuggestion {

  public record Command(WorkspaceId workspace, SuggestionId suggestion) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(suggestion, "suggestion");
    }
  }

  private final Grants grants;
  private final SettingsStore settings;
  private final Suggestions suggestions;
  private final Clock clock;

  public ReadSuggestion(Grants grants, SettingsStore settings,
      Suggestions suggestions, Clock clock) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.settings = Objects.requireNonNull(settings, "settings");
    this.suggestions = Objects.requireNonNull(suggestions, "suggestions");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  public Uni<Suggestion> execute(Command command) {
    return grants.in(command.workspace())
        .flatMap(granted -> settings.of(command.workspace())
            .invoke(AssistanceSettings::requireEnabled)
            .flatMap(current -> find(command, granted)
                .map(found -> found.seenAt(clock.instant(), current))));
  }

  private Uni<Suggestion> find(Command command, WorkspaceGrants granted) {
    return suggestions.find(command.workspace(), command.suggestion())
        .onItem().ifNull().failWith(AssistanceError::notFound)
        .invoke(found -> found.requireReadableBy(granted));
  }
}
