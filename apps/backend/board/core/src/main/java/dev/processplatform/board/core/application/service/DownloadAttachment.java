package dev.processplatform.board.core.application.service;

import java.util.Objects;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.domain.model.Attachment;
import dev.processplatform.board.core.domain.model.Attachment.StoredFile;
import dev.processplatform.board.core.domain.model.AttachmentContent;
import dev.processplatform.board.core.domain.model.AttachmentId;
import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.port.out.AttachmentFiles;
import dev.processplatform.board.core.domain.port.out.Attachments;
import dev.processplatform.board.core.domain.port.out.Cards;
import dev.processplatform.board.core.domain.port.out.Grants;
import io.smallrye.mutiny.Uni;

/**
 * Lê o arquivo de um anexo do cartão, com a permissão conferida a cada leitura
 * (ADR 0036). O anexo que é link não tem arquivo e responde como inexistente.
 */
public final class DownloadAttachment {

  public record Command(WorkspaceId workspace, CardId card,
      AttachmentId attachment) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(card, "card");
      Objects.requireNonNull(attachment, "attachment");
    }
  }

  /** O anexo e o conteúdo do arquivo dele. */
  public record Download(Attachment attachment, AttachmentContent content) {

    public Download {
      Objects.requireNonNull(attachment, "attachment");
      Objects.requireNonNull(content, "content");
    }
  }

  private final Grants grants;
  private final Cards cards;
  private final Attachments attachments;
  private final AttachmentFiles files;

  public DownloadAttachment(Grants grants, Cards cards,
      Attachments attachments, AttachmentFiles files) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.cards = Objects.requireNonNull(cards, "cards");
    this.attachments = Objects.requireNonNull(attachments, "attachments");
    this.files = Objects.requireNonNull(files, "files");
  }

  public Uni<Download> execute(Command command) {
    WorkspaceId workspace = command.workspace();
    return grants.in(workspace)
        .invoke(granted -> granted.require(BoardPermission.READ))
        .flatMap(granted -> CardLookup.require(cards, workspace,
            command.card()))
        .flatMap(card -> attachments.find(workspace, command.card(),
            command.attachment()))
        .onItem().ifNull()
        .failWith(() -> BoardError.notFound("Anexo não encontrado"))
        .flatMap(attachment -> download(workspace, attachment));
  }

  private Uni<Download> download(WorkspaceId workspace,
      Attachment attachment) {
    if (!(attachment.source() instanceof StoredFile file)) {
      return Uni.createFrom().failure(
          BoardError.notFound("O anexo é um link e não tem arquivo"));
    }
    return files.read(workspace, attachment)
        .map(bytes -> new Download(attachment,
            new AttachmentContent(file.mediaType(), bytes)));
  }
}
