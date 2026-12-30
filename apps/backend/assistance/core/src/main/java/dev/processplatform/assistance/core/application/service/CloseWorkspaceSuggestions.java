package dev.processplatform.assistance.core.application.service;

import java.util.List;
import java.util.Objects;

import dev.processplatform.assistance.core.domain.model.Suggestion;
import dev.processplatform.assistance.core.domain.model.SuggestionFailure;
import dev.processplatform.assistance.core.domain.model.WorkspaceClosure;
import dev.processplatform.assistance.core.domain.port.out.PendingSuggestions;
import dev.processplatform.assistance.core.domain.port.out.Suggestions;
import dev.processplatform.assistance.core.domain.port.out.WorkspaceClosures;
import io.smallrye.mutiny.Multi;
import io.smallrye.mutiny.Uni;

/**
 * Marca o workspace excluído e encerra as sugestões que aguardavam, o que
 * também apaga o texto das pessoas. A entrega repetida não muda nada.
 */
public final class CloseWorkspaceSuggestions {

  public record Command(WorkspaceClosure closure) {

    public Command {
      Objects.requireNonNull(closure, "closure");
    }
  }

  private final WorkspaceClosures closures;
  private final PendingSuggestions pending;
  private final Suggestions suggestions;

  public CloseWorkspaceSuggestions(WorkspaceClosures closures,
      PendingSuggestions pending, Suggestions suggestions) {
    this.closures = Objects.requireNonNull(closures, "closures");
    this.pending = Objects.requireNonNull(pending, "pending");
    this.suggestions = Objects.requireNonNull(suggestions, "suggestions");
  }

  /** Quantas sugestões esta entrega encerrou. */
  public Uni<Integer> execute(Command command) {
    return closures.markClosed(command.closure())
        .flatMap(marked -> pending
            .pendingIn(command.closure().workspace()))
        .flatMap(this::end);
  }

  private Uni<Boolean> end(Suggestion suggestion) {
    return suggestions
        .conclude(suggestion.failed(SuggestionFailure.WORKSPACE_DELETED))
        .call(concluded -> concluded.booleanValue()
            ? suggestions.discardParts(suggestion.workspace(), suggestion.id())
            : Uni.createFrom().voidItem());
  }

  private Uni<Integer> end(List<Suggestion> open) {
    return Multi.createFrom().iterable(open)
        .onItem().transformToUniAndConcatenate(this::end)
        .select().where(concluded -> concluded).collect().asList()
        .map(List::size);
  }
}
