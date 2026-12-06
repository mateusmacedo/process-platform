package dev.playground.board.adapters.in.rest;

import dev.playground.board.core.domain.model.Attachment;
import java.util.List;

/** Os anexos do cartão, todos, do mais antigo ao mais recente. */
public record AttachmentsResponse(List<AttachmentResponse> items) {

  static AttachmentsResponse of(List<Attachment> attachments) {
    return new AttachmentsResponse(
        attachments.stream().map(AttachmentResponse::of).toList());
  }
}
