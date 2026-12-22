package dev.processplatform.board.core.application.service;

import java.time.Clock;
import java.util.Objects;

import dev.processplatform.board.core.domain.model.Attachment;
import dev.processplatform.board.core.domain.model.AttachmentId;
import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.port.out.AttachmentFiles;
import dev.processplatform.board.core.domain.port.out.Attachments;
import dev.processplatform.board.core.domain.port.out.Cards;
import dev.processplatform.board.core.domain.port.out.Grants;
import io.smallrye.mutiny.Uni;

/**
 * Tira o anexo do cartão.
 *
 * <p>
 * NOTE: o anexo sai primeiro, na transação da tabela; o arquivo é apagado
 * depois. Se o armazenamento falha nessa hora, o arquivo fica sem anexo, e o
 * comando continua valendo.
 */
public final class RemoveAttachment {

  public static final BoardPermission REQUIRED = AttachmentWrites.REQUIRED;

  public record Command(CardTarget target, AttachmentId attachment) {

    public Command {
      Objects.requireNonNull(target, "target");
      Objects.requireNonNull(attachment, "attachment");
    }
  }

  private final AttachmentWrites writes;
  private final AttachmentFiles files;

  public RemoveAttachment(Grants grants, Cards cards, Attachments attachments,
      AttachmentFiles files, Clock clock) {
    this.writes = new AttachmentWrites(grants, cards, attachments, clock);
    this.files = Objects.requireNonNull(files, "files");
  }

  public Uni<Void> execute(Command command) {
    CardTarget target = command.target();
    return writes.authorize(target)
        .flatMap(context -> writes.remove(target, command.attachment(),
            writes.authorship(target, context), context))
        .call(removed -> discardFile(target.workspace(), removed))
        .replaceWithVoid();
  }

  private Uni<Void> discardFile(WorkspaceId workspace, Attachment removed) {
    if (!removed.isStoredFile()) {
      return Uni.createFrom().voidItem();
    }
    return files.discard(workspace, removed);
  }
}
