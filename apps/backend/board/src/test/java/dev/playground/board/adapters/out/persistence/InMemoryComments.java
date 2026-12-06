package dev.playground.board.adapters.out.persistence;

import dev.playground.board.persistence.Outcome;
import dev.playground.board.core.BoardError;
import dev.playground.board.core.domain.model.CardId;
import dev.playground.board.core.domain.model.Change;
import dev.playground.board.core.domain.model.CommandContext;
import dev.playground.board.core.domain.model.Comment;
import dev.playground.board.core.domain.model.CommentId;
import dev.playground.board.core.domain.model.WorkspaceId;
import dev.playground.board.core.domain.port.out.Comments;
import io.quarkus.test.Mock;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Segue o contrato da porta (os comentários do cartão do mais antigo ao mais
 * recente; a remoção do que já saiu responde {@code not_found}); a gravação de
 * verdade é testada no adaptador do DynamoDB.
 */
@Mock
@ApplicationScoped
public class InMemoryComments implements Comments {

  private static final Comparator<Comment> BY_CREATION = Comparator
      .comparing(Comment::createdAt)
      .thenComparing(comment -> comment.id().value());

  private final Map<String, Comment> stored = new ConcurrentHashMap<>();
  private final InMemoryReceipts receipts;

  InMemoryComments(InMemoryReceipts receipts) {
    this.receipts = receipts;
  }

  public void clear() {
    stored.clear();
  }

  public void put(WorkspaceId workspace, Comment comment) {
    stored.put(key(workspace, comment.id()), comment);
  }

  public Comment get(WorkspaceId workspace, CommentId id) {
    return stored.get(key(workspace, id));
  }

  @Override
  public Uni<Comment> find(WorkspaceId workspace, CardId card, CommentId id) {
    return Uni.createFrom().item(() -> {
      Comment comment = stored.get(key(workspace, id));
      return comment != null && comment.card().equals(card) ? comment : null;
    });
  }

  @Override
  public Uni<Results> list(WorkspaceId workspace, Listing listing) {
    return Uni.createFrom().item(() -> {
      List<Comment> ordered = new ArrayList<>();
      for (Map.Entry<String, Comment> entry : stored.entrySet()) {
        boolean ofTheCard = entry.getKey().startsWith(workspace.value() + "/")
            && entry.getValue().card().equals(listing.card());
        if (ofTheCard) {
          ordered.add(entry.getValue());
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
    });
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
      receipts.record(workspace, context, Outcome.CREATED, saved,
          creation.facts());
      return saved;
    });
  }

  @Override
  public Uni<Void> delete(WorkspaceId workspace, Change<Comment> removal,
      CommandContext context) {
    return Uni.createFrom().item(() -> {
      Comment removed = stored.remove(key(workspace, removal.state().id()));
      if (removed == null) {
        throw BoardError.notFound("Comentário não encontrado");
      }
      receipts.record(workspace, context, Outcome.DELETED, null,
          removal.facts());
      return null;
    });
  }

  private static int positionAfter(List<Comment> ordered, String cursor) {
    for (int index = 0; index < ordered.size(); index++) {
      if (ordered.get(index).id().value().equals(cursor)) {
        return index + 1;
      }
    }
    throw BoardError.invalidInput("Cursor da lista de comentários inválido");
  }

  private static String key(WorkspaceId workspace, CommentId id) {
    return workspace.value() + "/" + id.value();
  }
}
