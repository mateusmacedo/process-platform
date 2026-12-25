package dev.processplatform.board.core.application.service;

import java.time.Clock;
import java.util.Objects;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.domain.model.Actor;
import dev.processplatform.board.core.domain.model.Attachment;
import dev.processplatform.board.core.domain.model.AttachmentId;
import dev.processplatform.board.core.domain.model.Authorship;
import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.Card;
import dev.processplatform.board.core.domain.model.CommandContext;
import dev.processplatform.board.core.domain.port.out.Attachments;
import dev.processplatform.board.core.domain.port.out.Cards;
import dev.processplatform.board.core.domain.port.out.Grants;
import io.smallrye.mutiny.Uni;

/**
 * A entrada e a saída de um anexo no cartão: confere a permissão, lê o cartão,
 * confere a revisão dele quando quem pede a mandou e grava sobre a revisão
 * lida, tentando de novo quando outro pedido grava antes
 * ({@link WriteAttempts}).
 */
final class AttachmentWrites {

  static final BoardPermission REQUIRED = BoardPermission.UPDATE;

  private static final String BUSY = "O cartão recebeu outras mudanças ao"
      + " mesmo tempo. Tente de novo.";

  private final Grants grants;
  private final Cards cards;
  private final Attachments attachments;
  private final Clock clock;

  AttachmentWrites(Grants grants, Cards cards, Attachments attachments,
      Clock clock) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.cards = Objects.requireNonNull(cards, "cards");
    this.attachments = Objects.requireNonNull(attachments, "attachments");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  /** O pedido de quem pode alterar o quadro, com o autor conhecido. */
  Uni<CommandContext> authorize(CardTarget target) {
    return grants.in(target.workspace())
        .invoke(granted -> granted.require(REQUIRED))
        .map(granted -> target.request().by(Actor.of(granted.person())));
  }

  Authorship authorship(CardTarget target, CommandContext context) {
    return new Authorship(target.workspace(), context.actor(),
        clock.instant());
  }

  /** Confere, antes de gravar o arquivo, que o cartão aceita o anexo. */
  Uni<Card> requireRoom(CardTarget target, Attachment attachment,
      Authorship by) {
    return readCard(target).invoke(read -> read.attach(attachment, by));
  }

  Uni<Attachment> add(CardTarget target, Attachment attachment, Authorship by,
      CommandContext context) {
    return WriteAttempts.retrying(cards, target.subject(context),
        () -> readCard(target)
            .flatMap(read -> WriteAttempts.stale(attachments.add(
                target.workspace(), read.attach(attachment, by), attachment,
                context))),
        BUSY);
  }

  /** Tira o anexo do cartão e emite o anexo que saiu. */
  Uni<Attachment> remove(CardTarget target, AttachmentId id, Authorship by,
      CommandContext context) {
    return WriteAttempts.retrying(cards, target.subject(context),
        () -> readCard(target)
            .flatMap(read -> requireAttachment(target, id)
                .flatMap(found -> WriteAttempts
                    .stale(attachments.remove(target.workspace(),
                        read.detach(found, by), found, context))
                    .replaceWith(found))),
        BUSY);
  }

  private Uni<Card> readCard(CardTarget target) {
    return CardLookup.requireLive(cards, target.workspace(), target.card())
        .invoke(read -> CardPolicy.requireExpected(read, target));
  }

  private Uni<Attachment> requireAttachment(CardTarget target,
      AttachmentId id) {
    return attachments.find(target.workspace(), target.card(), id).onItem()
        .ifNull().failWith(() -> BoardError.notFound("Anexo não encontrado"));
  }
}
