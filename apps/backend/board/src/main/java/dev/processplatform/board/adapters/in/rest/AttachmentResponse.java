package dev.processplatform.board.adapters.in.rest;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

import dev.processplatform.board.core.domain.model.Attachment;
import dev.processplatform.board.core.domain.model.Attachment.StoredFile;
import dev.processplatform.board.core.domain.model.Attachment.WebLink;

/**
 * NOTE: {@code kind} é {@code file} ou {@code link}. O arquivo traz
 * {@code mediaType} e {@code size}, em bytes, e o conteúdo sai em
 * {@code .../attachments/{id}/content}; o link traz {@code url}. O campo que
 * não é do tipo do anexo vem {@code null}. {@code addedBy} é o ID interno da
 * pessoa que anexou, e {@code addedAt}, o instante em ISO-8601.
 */
public record AttachmentResponse(String id, String cardId, String name,
    String kind, @Schema(nullable = true) String mediaType,
    @Schema(nullable = true) Long size, @Schema(nullable = true) String url,
    String addedBy,
    String addedAt) {

  static AttachmentResponse of(Attachment attachment) {
    String kind = "link";
    String mediaType = null;
    Long size = null;
    String url = null;
    if (attachment
        .source() instanceof StoredFile(String fileMediaType, long fileSize)) {
      kind = "file";
      mediaType = fileMediaType;
      size = fileSize;
    }
    if (attachment.source() instanceof WebLink link) {
      url = link.url();
    }
    return new AttachmentResponse(attachment.id().value(),
        attachment.card().value(), attachment.name(), kind, mediaType, size,
        url, attachment.addedBy().value(), attachment.addedAt().toString());
  }
}
