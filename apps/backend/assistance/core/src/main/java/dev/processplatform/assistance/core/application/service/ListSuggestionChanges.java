package dev.processplatform.assistance.core.application.service;

import java.util.Objects;
import java.util.Optional;

import dev.processplatform.assistance.core.domain.model.SuggestionChanges;
import dev.processplatform.assistance.core.domain.model.WorkspaceGrants;
import dev.processplatform.assistance.core.domain.model.WorkspaceId;
import dev.processplatform.assistance.core.domain.port.out.ChangedSuggestions;
import dev.processplatform.assistance.core.domain.port.out.Grants;
import io.smallrye.mutiny.Uni;

/**
 * O que mudou nas sugestões que a pessoa pode ver: as dela e, com
 * {@code suggestions:read} e a permissão da intenção, as de outras.
 */
public final class ListSuggestionChanges {

  public record Command(WorkspaceId workspace, Optional<String> after) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(after, "after");
    }
  }

  private final Grants grants;
  private final ChangedSuggestions changed;

  public ListSuggestionChanges(Grants grants, ChangedSuggestions changed) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.changed = Objects.requireNonNull(changed, "changed");
  }

  public Uni<SuggestionChanges> execute(Command command) {
    return grants.in(command.workspace())
        .flatMap(granted -> changed
            .after(command.workspace(), command.after())
            .map(page -> visibleTo(granted, page)));
  }

  private static SuggestionChanges visibleTo(WorkspaceGrants granted,
      SuggestionChanges page) {
    return new SuggestionChanges(page.changes().stream()
        .filter(change -> change.isVisibleTo(granted)).toList(), page.cursor(),
        page.hasMore());
  }
}
