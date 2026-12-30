package dev.processplatform.assistance.core.application.service;

import java.time.Clock;
import java.util.List;
import java.util.Objects;

import dev.processplatform.assistance.core.domain.model.AssistanceSettings;
import dev.processplatform.assistance.core.domain.model.Suggestion;
import dev.processplatform.assistance.core.domain.model.WorkspaceGrants;
import dev.processplatform.assistance.core.domain.model.WorkspaceId;
import dev.processplatform.assistance.core.domain.port.out.Grants;
import dev.processplatform.assistance.core.domain.port.out.PendingSuggestions;
import dev.processplatform.assistance.core.domain.port.out.SettingsStore;
import io.smallrye.mutiny.Uni;

/**
 * Os pedidos que ainda aguardam resposta e que a pessoa pode ler, de um processo
 * ou do espaço inteiro. O que passou do prazo ou da validade já não aguarda.
 */
public final class ListOpenSuggestions {

  /**
   * @param processId
   *          o processo dos pedidos, ou nulo para o espaço inteiro
   */
  public record Command(WorkspaceId workspace, String processId) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
    }
  }

  private final Grants grants;
  private final SettingsStore settings;
  private final PendingSuggestions pending;
  private final Clock clock;

  public ListOpenSuggestions(Grants grants, SettingsStore settings,
      PendingSuggestions pending, Clock clock) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.settings = Objects.requireNonNull(settings, "settings");
    this.pending = Objects.requireNonNull(pending, "pending");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  public Uni<List<Suggestion>> execute(Command command) {
    return grants.in(command.workspace())
        .flatMap(granted -> settings.of(command.workspace())
            .flatMap(current -> pending.pendingIn(command.workspace())
                .map(found -> openTo(command, granted, current, found))));
  }

  private List<Suggestion> openTo(Command command, WorkspaceGrants granted,
      AssistanceSettings current, List<Suggestion> found) {
    return found.stream()
        .filter(item -> item.isReadableBy(granted))
        .filter(item -> command.processId() == null
            || command.processId().equals(item.base().processId()))
        .map(item -> item.seenAt(clock.instant(), current))
        .filter(Suggestion::isPending).toList();
  }
}
