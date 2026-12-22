package dev.processplatform.board.core.domain.port.out;

import java.util.List;

import dev.processplatform.board.core.domain.model.Attachment;
import dev.processplatform.board.core.domain.model.AttachmentId;
import dev.processplatform.board.core.domain.model.Card;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.Change;
import dev.processplatform.board.core.domain.model.CommandContext;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;

/**
 * NOTE: {@code find} emite o anexo do cartão, ou {@code null} quando o cartão
 * não o tem, com leitura forte. {@code list} emite todos os anexos do cartão,
 * do mais antigo ao mais recente. As escritas recebem a mudança do cartão, com
 * os fatos, e o contexto do comando, e gravam numa só transação o cartão, com
 * a condição da revisão lida, o anexo, um item de outbox e um de histórico por
 * fato e a chave de idempotência do contexto (ADR 0032 e ADR 0037).
 * {@code add} grava o anexo novo e emite o anexo gravado, ou o do pedido que
 * gravou antes com a mesma chave; {@code remove} apaga o anexo. As duas falham
 * com o erro de domínio {@code precondition_failed} quando o cartão mudou
 * desde a leitura, e {@code remove}, com {@code not_found} quando o anexo já
 * saiu.
 */
public interface Attachments {

  Uni<Attachment> find(WorkspaceId workspace, CardId card, AttachmentId id);

  Uni<List<Attachment>> list(WorkspaceId workspace, CardId card);

  Uni<Attachment> add(WorkspaceId workspace, Change<Card> change,
      Attachment attachment, CommandContext context);

  Uni<Void> remove(WorkspaceId workspace, Change<Card> change,
      Attachment attachment, CommandContext context);
}
