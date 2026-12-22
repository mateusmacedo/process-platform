package dev.processplatform.board.core.domain.port.out;

import java.util.List;
import java.util.Objects;

import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.Change;
import dev.processplatform.board.core.domain.model.CommandContext;
import dev.processplatform.board.core.domain.model.Comment;
import dev.processplatform.board.core.domain.model.CommentId;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;

/**
 * NOTE: {@code find} emite o comentário do cartão, ou {@code null} quando o
 * cartão não o tem, com leitura forte. {@code list} emite os comentários do
 * cartão do mais antigo ao mais recente, até {@code limit} por página; o
 * cursor da página seguinte é {@code null} na última, e um cursor que ela não
 * emitiu é entrada inválida. As escritas recebem a mudança com os fatos e o
 * contexto do comando e gravam numa só transação o comentário, um item de
 * outbox por fato e a chave de idempotência do contexto (ADR 0032 e ADR 0037);
 * a mudança nunca chega vazia. {@code create} emite o comentário gravado;
 * {@code delete} falha com o erro de domínio {@code not_found} quando o
 * comentário já saiu.
 */
public interface Comments {

  Uni<Comment> find(WorkspaceId workspace, CardId card, CommentId id);

  Uni<Results> list(WorkspaceId workspace, Listing listing);

  Uni<Comment> create(WorkspaceId workspace, Change<Comment> creation,
      CommandContext context);

  Uni<Void> delete(WorkspaceId workspace, Change<Comment> removal,
      CommandContext context);

  /** NOTE: {@code cursor} é {@code null} na primeira página. */
  record Listing(CardId card, String cursor, int limit) {

    public Listing {
      Objects.requireNonNull(card, "card");
    }
  }

  record Results(List<Comment> comments, String nextCursor) {

    public Results {
      comments = List.copyOf(comments);
    }
  }
}
