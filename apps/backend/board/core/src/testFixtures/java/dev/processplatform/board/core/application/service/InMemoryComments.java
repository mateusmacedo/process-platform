package dev.processplatform.board.core.application.service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.application.service.WriteRecorder.Effect;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.Change;
import dev.processplatform.board.core.domain.model.CommandContext;
import dev.processplatform.board.core.domain.model.Comment;
import dev.processplatform.board.core.domain.model.CommentId;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.port.out.Comments;
import io.smallrye.mutiny.Uni;

/**
 * Segue o contrato da porta: os comentários de cada cartão do mais antigo ao
 * mais recente, e a remoção do que já saiu responde {@code not_found}.
 */
public class InMemoryComments implements Comments {

  private static final Comparator<Comment> BY_CREATION = Comparator
      .comparing(Comment::createdAt)
      .thenComparing(comment -> comment.id().value());

  private final WriteRecorder recorder;
  private final Map<WorkspaceId, Map<CommentId, Comment>> stored = new LinkedHashMap<>();

  public InMemoryComments(WriteRecorder recorder) {
    this.recorder = recorder;
  }

  public void clear() {
    stored.clear();
  }

  public void put(WorkspaceId workspace, Comment comment) {
    of(workspace).put(comment.id(), comment);
  }

  public Comment get(WorkspaceId workspace, CommentId id) {
    return of(workspace).get(id);
  }

  @Override
  public Uni<Comment> find(WorkspaceId workspace, CardId card, CommentId id) {
    return Uni.createFrom().item(() -> {
      Comment comment = of(workspace).get(id);
      return comment != null && comment.card().equals(card) ? comment : null;
    });
  }

  @Override
  public Uni<Results> list(WorkspaceId workspace, Listing listing) {
    return Uni.createFrom().item(() -> page(workspace, listing));
  }

  @Override
  public Uni<Comment> create(WorkspaceId workspace, Change<Comment> creation,
      CommandContext context) {
    return Uni.createFrom().item(() -> {
      Comment comment = creation.state();
      Comment saved = new Comment(comment.id(), comment.card(),
          comment.author(), comment.text(), comment.createdAt(),
          comment.revision().next());
      put(workspace, saved);
      recorder.commit(workspace, context, Effect.CREATED, saved,
          creation.facts());
      return saved;
    });
  }

  @Override
  public Uni<Void> delete(WorkspaceId workspace, Change<Comment> removal,
      CommandContext context) {
    return Uni.createFrom().item(() -> {
      Comment removed = of(workspace).remove(removal.state().id());
      if (removed == null) {
        throw BoardError.notFound("Comentário não encontrado");
      }
      recorder.commit(workspace, context, Effect.DELETED, null,
          removal.facts());
      return null;
    });
  }

  private Results page(WorkspaceId workspace, Listing listing) {
    List<Comment> ordered = new ArrayList<>();
    for (Comment comment : of(workspace).values()) {
      if (comment.card().equals(listing.card())) {
        ordered.add(comment);
      }
    }
    ordered.sort(BY_CREATION);
    int start = listing.cursor() == null
        ? 0
        : positionAfter(ordered, listing.cursor());
    int end = Math.min(start + listing.limit(), ordered.size());
    String next = end < ordered.size()
        ? ordered.get(end - 1).id().value()
        : null;
    return new Results(ordered.subList(start, end), next);
  }

  private static int positionAfter(List<Comment> ordered, String cursor) {
    for (int index = 0; index < ordered.size(); index++) {
      if (ordered.get(index).id().value().equals(cursor)) {
        return index + 1;
      }
    }
    throw BoardError.invalidInput("Cursor da lista de comentários inválido");
  }

  private Map<CommentId, Comment> of(WorkspaceId workspace) {
    return stored.computeIfAbsent(workspace, key -> new LinkedHashMap<>());
  }
}
