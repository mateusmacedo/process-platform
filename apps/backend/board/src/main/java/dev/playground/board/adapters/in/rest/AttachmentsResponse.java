package dev.playground.board.adapters.in.rest;

import java.util.List;

import dev.playground.board.core.domain.model.Attachment;

/** Os anexos do cartão, todos, do mais antigo ao mais recente. */
public record AttachmentsResponse(List<AttachmentResponse> items) {

  static AttachmentsResponse of(List<Attachment> attachments) {
    return new AttachmentsResponse(
        attachments.stream().map(AttachmentResponse::of).toList());
  }
}
