package dev.processplatform.task.core.domain.model;

import java.time.Instant;
import java.util.Objects;

import dev.processplatform.process.graph.domain.model.FileReference;

/**
 * O registro de um arquivo enviado numa tarefa: o campo, o nome, o tipo de
 * mídia e o tamanho, quem enviou, o resumo do pedido e até quando o envio vale.
 */
public record TaskFile(FileLocation location, String fieldId, String name,
    String mediaType, int size, PersonId author, String requestHash,
    Instant expiresAt) {

  /** O tamanho máximo do nome. */
  public static final int NAME_MAX_LENGTH = 255;

  public TaskFile {
    Objects.requireNonNull(location, "location");
    Texts.require(fieldId, "o id do campo");
    Texts.require(name, "o nome do arquivo");
    Texts.require(mediaType, "o tipo de mídia");
    Objects.requireNonNull(author, "author");
    Texts.require(requestHash, "o resumo do pedido");
    Objects.requireNonNull(expiresAt, "expiresAt");
  }

  public String id() {
    return location.fileId();
  }

  public boolean isExpired(Instant now) {
    return !expiresAt.isAfter(now);
  }

  public FileReference reference() {
    return new FileReference(id(), location.task().value(), name, mediaType,
        size);
  }
}
