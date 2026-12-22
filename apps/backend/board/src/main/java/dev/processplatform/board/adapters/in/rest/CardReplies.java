package dev.processplatform.board.adapters.in.rest;

import org.jboss.resteasy.reactive.RestResponse;

import dev.processplatform.board.core.application.service.CardView;
import dev.processplatform.board.core.domain.model.Card;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.port.out.Boards;
import dev.processplatform.board.persistence.Outcome;
import dev.processplatform.board.persistence.Receipt;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;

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
    return viewOf(workspaceId, receipt)
        .map(view -> reply(receipt.outcome(), view));
  }

  /**
   * A repetição do pedido de {@code idempotencyKey}, que diz se foi ele quem
   * reservou a execução do cartão.
   */
  Uni<RestResponse<CardResponse>> replay(String workspaceId, Receipt receipt,
      String idempotencyKey) {
    return viewOf(workspaceId, receipt)
        .map(view -> reply(receipt.outcome(), view, idempotencyKey));
  }

  /** O cartão que o recibo guardou, desenhado com o quadro como está agora. */
  Uni<CardView> viewOf(String workspaceId, Receipt receipt) {
    Card card = receipt.result(Card.class);
    return boards.find(new WorkspaceId(workspaceId), card.board())
        .map(board -> CardView.of(card, board));
  }

  static RestResponse<CardResponse> reply(Outcome outcome, CardView view) {
    return reply(outcome, CardResponse.of(view), view);
  }

  static RestResponse<CardResponse> reply(Outcome outcome, CardView view,
      String idempotencyKey) {
    return reply(outcome, CardResponse.of(view, idempotencyKey), view);
  }

  private static RestResponse<CardResponse> reply(Outcome outcome,
      CardResponse body, CardView view) {
    RestResponse.Status status = outcome == Outcome.CREATED
        ? RestResponse.Status.CREATED
        : RestResponse.Status.OK;
    return RestResponse.ResponseBuilder.create(status, body)
        .tag(Revisions.toEtag(view.card().revision())).build();
  }
}
