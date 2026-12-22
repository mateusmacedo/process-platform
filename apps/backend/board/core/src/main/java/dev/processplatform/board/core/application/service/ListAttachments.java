package dev.processplatform.board.core.application.service;

import java.util.List;
import java.util.Objects;

import dev.processplatform.board.core.domain.model.Attachment;
import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.port.out.Attachments;
import dev.processplatform.board.core.domain.port.out.Cards;
import dev.processplatform.board.core.domain.port.out.Grants;
import io.smallrye.mutiny.Uni;

/**
 * Lista os anexos do cartão, do mais antigo ao mais recente, todos de uma vez:
 * o cartão tem no máximo {@value
 * dev.processplatform.board.core.domain.model.Card#ATTACHMENTS_MAX}.
 */
public final class ListAttachments {

  public record Command(WorkspaceId workspace, CardId card) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(card, "card");
    }
  }

  private final Grants grants;
  private final Cards cards;
  private final Attachments attachments;

  public ListAttachments(Grants grants, Cards cards, Attachments attachments) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.cards = Objects.requireNonNull(cards, "cards");
    this.attachments = Objects.requireNonNull(attachments, "attachments");
  }

  public Uni<List<Attachment>> execute(Command command) {
    return grants.in(command.workspace())
        .invoke(granted -> granted.require(BoardPermission.READ))
        .flatMap(granted -> CardLookup.require(cards, command.workspace(),
            command.card()))
        .flatMap(card -> attachments.list(command.workspace(),
            command.card()));
  }
}
