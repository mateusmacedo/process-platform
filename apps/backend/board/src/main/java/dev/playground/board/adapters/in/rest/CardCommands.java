package dev.playground.board.adapters.in.rest;

import dev.playground.board.adapters.out.persistence.Outcome;
import dev.playground.board.core.application.service.CardTarget;
import dev.playground.board.core.application.service.CardView;
import dev.playground.board.core.domain.model.CardId;
import dev.playground.board.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import java.util.function.Function;
import org.jboss.resteasy.reactive.RestResponse;

/**
 * Os comandos de política do cartão (etiquetas, prazo e checklist): o
 * {@code If-Match} opcional vira o alvo do comando, e a resposta é o cartão
 * com a revisão nova, ou a do recibo, na repetição da chave.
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
      Function<CardTarget, Uni<CardView>> intention) {
    return commands.run(addressed.workspaceId(), addressed.idempotencyKey(),
        command -> intention
            .apply(new CardTarget(new WorkspaceId(addressed.workspaceId()),
                new CardId(addressed.cardId()),
                Revisions.fromOptionalIfMatch(addressed.ifMatch()), command))
            .map(view -> CardReplies.reply(Outcome.CHANGED, view)),
        receipt -> replies.replay(addressed.workspaceId(), receipt));
  }
}
