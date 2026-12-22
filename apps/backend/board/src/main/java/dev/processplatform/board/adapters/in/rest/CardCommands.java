package dev.processplatform.board.adapters.in.rest;

import java.util.function.Function;

import org.jboss.resteasy.reactive.RestResponse;

import dev.processplatform.board.core.application.service.CardTarget;
import dev.processplatform.board.core.application.service.CardView;
import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.persistence.Outcome;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;

/**
 * Os comandos de política do cartão (etiquetas, prazo, checklist, pai e
 * bloqueadores): o {@code If-Match} opcional vira o alvo do comando, e a
 * resposta é o cartão com a revisão nova, ou a do recibo, na repetição da
 * chave.
 */
@ApplicationScoped
public class CardCommands {

  private final Commands commands;
  private final CardReplies replies;

  CardCommands(Commands commands, CardReplies replies) {
    this.commands = commands;
    this.replies = replies;
  }

  /** O cartão endereçado pelo pedido e as chaves de escrita dele. */
  record Addressed(String workspaceId, String cardId, String ifMatch,
      String idempotencyKey) {
  }

  Uni<RestResponse<CardResponse>> run(Addressed addressed,
      BoardPermission required,
      Function<CardTarget, Uni<CardView>> intention) {
    return answered(addressed, required, intention, Outcome.CHANGED);
  }

  /** O comando que cria um cartão a partir do endereçado e responde o novo. */
  Uni<RestResponse<CardResponse>> create(Addressed addressed,
      BoardPermission required,
      Function<CardTarget, Uni<CardView>> intention) {
    return answered(addressed, required, intention, Outcome.CREATED);
  }

  private Uni<RestResponse<CardResponse>> answered(Addressed addressed,
      BoardPermission required, Function<CardTarget, Uni<CardView>> intention,
      Outcome outcome) {
    return commands.run(addressed.workspaceId(), required,
        addressed.idempotencyKey(),
        command -> intention
            .apply(new CardTarget(new WorkspaceId(addressed.workspaceId()),
                new CardId(addressed.cardId()),
                Revisions.fromOptionalIfMatch(addressed.ifMatch()), command))
            .map(view -> CardReplies.reply(outcome, view)),
        receipt -> replies.replay(addressed.workspaceId(), receipt));
  }
}
