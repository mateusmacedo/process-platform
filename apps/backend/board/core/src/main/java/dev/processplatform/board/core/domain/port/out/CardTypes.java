package dev.processplatform.board.core.domain.port.out;

import java.util.List;

import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.CardType;
import dev.processplatform.board.core.domain.model.CardTypeId;
import dev.processplatform.board.core.domain.model.Change;
import dev.processplatform.board.core.domain.model.CommandContext;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;

/**
 * NOTE: {@code of} emite os tipos de cartão do quadro, em qualquer ordem, e
 * {@code find} emite o tipo, ou {@code null} quando o quadro não o tem, os dois
 * com leitura forte. As escritas recebem a mudança com os fatos e o contexto
 * do comando, e gravam numa só transação o tipo, um item de outbox por fato e
 * a chave de idempotência do contexto (ADR 0032 e ADR 0037); a mudança nunca
 * chega vazia. {@code create} e {@code save} emitem o tipo com a revisão nova;
 * {@code save} grava o nome, a cor e os campos sem tocar na contagem de
 * cartões do tipo, que só a troca de tipo de um cartão muda. {@code save} e
 * {@code delete} falham com o erro de domínio {@code precondition_failed}
 * quando a revisão do estado da mudança já não é a gravada, e {@code delete}
 * também quando um cartão passou a usar o tipo desde a leitura.
 */
public interface CardTypes {

  Uni<List<CardType>> of(WorkspaceId workspace, BoardId board);

  Uni<CardType> find(WorkspaceId workspace, BoardId board, CardTypeId id);

  Uni<CardType> create(WorkspaceId workspace, Change<CardType> creation,
      CommandContext context);

  Uni<CardType> save(WorkspaceId workspace, Change<CardType> change,
      CommandContext context);

  Uni<Void> delete(WorkspaceId workspace, Change<CardType> removal,
      CommandContext context);
}
