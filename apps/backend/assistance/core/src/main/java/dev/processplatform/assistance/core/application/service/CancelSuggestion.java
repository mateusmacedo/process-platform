package dev.processplatform.assistance.core.application.service;

import java.time.Clock;
import java.util.Objects;

import dev.processplatform.assistance.core.AssistanceError;
import dev.processplatform.assistance.core.domain.model.CancellationReport;
import dev.processplatform.assistance.core.domain.model.PersonId;
import dev.processplatform.assistance.core.domain.model.Suggestion;
import dev.processplatform.assistance.core.domain.model.SuggestionId;
import dev.processplatform.assistance.core.domain.model.WorkspaceId;
import dev.processplatform.assistance.core.domain.port.out.Grants;
import dev.processplatform.assistance.core.domain.port.out.OpenRequestStore;
import dev.processplatform.assistance.core.domain.port.out.SettingsStore;
import dev.processplatform.assistance.core.domain.port.out.Suggestions;
import io.smallrye.mutiny.Uni;

/**
 * Encerra uma sugestão que ainda aguarda, a pedido de quem a pediu ou de quem
 * tem {@code suggestions:read} e {@code suggestions:manage}. Cancelar o que já
 * tem desfecho não muda nada, e a resposta mostra o desfecho.
 *
 * <p>
 * NOTE: vale também com a chave do espaço desligada, porque cancelar apaga o
 * texto da pessoa.
 */
public final class CancelSuggestion {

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
  private final ReleaseRequestSlot releaseSlot;

  public CancelSuggestion(Grants grants, SettingsStore settings,
      Suggestions suggestions, OpenRequestStore openRequests, Clock clock) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.settings = Objects.requireNonNull(settings, "settings");
    this.suggestions = Objects.requireNonNull(suggestions, "suggestions");
    this.clock = Objects.requireNonNull(clock, "clock");
    this.releaseSlot = new ReleaseRequestSlot(openRequests, clock);
  }

  public Uni<CancellationReport> execute(Command command) {
    return grants.in(command.workspace())
        .flatMap(granted -> find(command)
            .invoke(found -> found.requireCancellableBy(granted))
            .flatMap(found -> found.isPending()
                ? cancel(command, found, granted.person())
                : unchanged(found)));
  }

  private Uni<CancellationReport> cancel(Command command, Suggestion found,
      PersonId requester) {
    Suggestion cancelled = found.cancelled();
    return suggestions.conclude(cancelled)
        .flatMap(concluded -> concluded.booleanValue()
            ? suggestions
                .discardParts(cancelled.workspace(), cancelled.id())
                .chain(() -> freeSlot(cancelled))
                .replaceWith(
                    CancellationReport.cancelled(cancelled, requester))
            : find(command).flatMap(this::unchanged));
  }

  private Uni<Void> freeSlot(Suggestion suggestion) {
    return releaseSlot.execute(new ReleaseRequestSlot.Command(
        suggestion.workspace(), suggestion.person(), suggestion.id()));
  }

  private Uni<Suggestion> find(Command command) {
    return suggestions.find(command.workspace(), command.suggestion())
        .onItem().ifNull().failWith(AssistanceError::notFound);
  }

  private Uni<CancellationReport> unchanged(Suggestion suggestion) {
    return settings.of(suggestion.workspace())
        .map(current -> suggestion.seenAt(clock.instant(), current))
        .map(CancellationReport::unchanged);
  }
}
