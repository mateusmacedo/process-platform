package dev.processplatform.board.core.application.service;

import java.time.Clock;
import java.util.Objects;
import java.util.function.Supplier;

import dev.processplatform.board.core.domain.model.Attachment;
import dev.processplatform.board.core.domain.model.AttachmentId;
import dev.processplatform.board.core.domain.model.Authorship;
import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.port.out.Attachments;
import dev.processplatform.board.core.domain.port.out.Cards;
import dev.processplatform.board.core.domain.port.out.Grants;
import io.smallrye.mutiny.Uni;

/** Anexa ao cartão o link da pessoa que faz o pedido. */
public final class AttachLink {

  public static final BoardPermission REQUIRED = AttachmentWrites.REQUIRED;

  public record Command(CardTarget target, String name, String url) {

    public Command {
      Objects.requireNonNull(target, "target");
    }
  }

  private final AttachmentWrites writes;
  private final Supplier<AttachmentId> ids;

  public AttachLink(Grants grants, Cards cards, Attachments attachments,
      Supplier<AttachmentId> ids, Clock clock) {
    this.writes = new AttachmentWrites(grants, cards, attachments, clock);
    this.ids = Objects.requireNonNull(ids, "ids");
  }

  public Uni<Attachment> execute(Command command) {
    CardTarget target = command.target();
    return writes.authorize(target).flatMap(context -> {
      Authorship by = writes.authorship(target, context);
      Attachment attachment = Attachment.webLink(ids.get(), target.card(),
          command.name(), command.url(), by);
      return writes.add(target, attachment, by, context);
    });
  }
}
