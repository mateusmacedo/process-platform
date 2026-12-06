package dev.playground.board.adapters.in.rest;

import dev.playground.board.adapters.out.persistence.Outcome;
import dev.playground.board.adapters.out.persistence.Receipt;
import dev.playground.board.core.application.service.CardView;
import dev.playground.board.core.domain.model.Card;
import dev.playground.board.core.domain.model.WorkspaceId;
import dev.playground.board.core.domain.port.out.Boards;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import org.jboss.resteasy.reactive.RestResponse;

/**
 * As respostas dos comandos de cartão. NOTE: o código do cartão segue o
 * prefixo atual do quadro, e as etiquetas, o catálogo atual dele, como na
 * leitura; por isso a repetição lê o quadro para desenhar o cartão guardado
 * no recibo.
 */
@ApplicationScoped
public class CardReplies {

  private final Boards boards;

  CardReplies(Boards boards) {
    this.boards = boards;
  }

  Uni<RestResponse<CardResponse>> replay(String workspaceId,
      Receipt receipt) {
    Card card = receipt.result(Card.class);
    return boards.find(new WorkspaceId(workspaceId), card.board())
        .map(board -> reply(receipt.outcome(), CardView.of(card, board)));
  }

  static RestResponse<CardResponse> reply(Outcome outcome, CardView view) {
    RestResponse.Status status = outcome == Outcome.CREATED
        ? RestResponse.Status.CREATED
        : RestResponse.Status.OK;
    return RestResponse.ResponseBuilder.create(status, CardResponse.of(view))
        .tag(Revisions.etag(view.card().revision())).build();
  }
}
