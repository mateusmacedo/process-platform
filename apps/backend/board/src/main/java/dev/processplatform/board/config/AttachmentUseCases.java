package dev.processplatform.board.config;

import java.time.Clock;

import dev.processplatform.board.core.application.service.AttachFile;
import dev.processplatform.board.core.application.service.AttachLink;
import dev.processplatform.board.core.application.service.DownloadAttachment;
import dev.processplatform.board.core.application.service.ListAttachments;
import dev.processplatform.board.core.application.service.RemoveAttachment;
import dev.processplatform.board.core.domain.model.AttachmentId;
import dev.processplatform.board.core.domain.port.out.AttachmentFiles;
import dev.processplatform.board.core.domain.port.out.Attachments;
import dev.processplatform.board.core.domain.port.out.Cards;
import dev.processplatform.board.core.domain.port.out.Grants;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Produces;

/** Os casos de uso dos anexos do cartão. */
@ApplicationScoped
public class AttachmentUseCases {

  @Produces
  @ApplicationScoped
  ListAttachments listAttachments(Grants grants, Cards cards,
      Attachments attachments) {
    return new ListAttachments(grants, cards, attachments);
  }

  @Produces
  @ApplicationScoped
  AttachFile attachFile(Grants grants, Cards cards, Attachments attachments,
      AttachmentFiles files, Clock clock) {
    return new AttachFile(grants, cards, attachments, files,
        () -> new AttachmentId(Ids.newId()), clock);
  }

  @Produces
  @ApplicationScoped
  AttachLink attachLink(Grants grants, Cards cards, Attachments attachments,
      Clock clock) {
    return new AttachLink(grants, cards, attachments,
        () -> new AttachmentId(Ids.newId()), clock);
  }

  @Produces
  @ApplicationScoped
  RemoveAttachment removeAttachment(Grants grants, Cards cards,
      Attachments attachments, AttachmentFiles files, Clock clock) {
    return new RemoveAttachment(grants, cards, attachments, files, clock);
  }

  @Produces
  @ApplicationScoped
  DownloadAttachment downloadAttachment(Grants grants, Cards cards,
      Attachments attachments, AttachmentFiles files) {
    return new DownloadAttachment(grants, cards, attachments, files);
  }
}
