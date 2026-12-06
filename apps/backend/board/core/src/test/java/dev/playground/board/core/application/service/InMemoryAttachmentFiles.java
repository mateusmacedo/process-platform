package dev.playground.board.core.application.service;

import dev.playground.board.core.domain.model.Attachment;
import dev.playground.board.core.domain.model.AttachmentContent;
import dev.playground.board.core.domain.model.WorkspaceId;
import dev.playground.board.core.domain.port.out.AttachmentFiles;
import io.smallrye.mutiny.Uni;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Segue o contrato da porta: os arquivos pelo workspace, pelo cartão e pelo
 * anexo; a leitura do que não existe falha, e o descarte nunca falha.
 */
class InMemoryAttachmentFiles implements AttachmentFiles {

  private final Map<String, byte[]> stored = new LinkedHashMap<>();
  private final List<String> discarded = new ArrayList<>();
  private boolean unavailable;

  /** O armazenamento passa a recusar a gravação. */
  void goDown() {
    unavailable = true;
  }

  boolean has(WorkspaceId workspace, Attachment attachment) {
    return stored.containsKey(key(workspace, attachment));
  }

  byte[] get(WorkspaceId workspace, Attachment attachment) {
    return stored.get(key(workspace, attachment));
  }

  List<String> discarded() {
    return List.copyOf(discarded);
  }

  @Override
  public Uni<Void> store(WorkspaceId workspace, Attachment attachment,
      AttachmentContent content) {
    if (unavailable) {
      return Uni.createFrom()
          .failure(new IllegalStateException("armazenamento fora do ar"));
    }
    return Uni.createFrom().item(() -> {
      stored.put(key(workspace, attachment), content.bytes());
      return null;
    });
  }

  @Override
  public Uni<byte[]> read(WorkspaceId workspace, Attachment attachment) {
    return Uni.createFrom().item(() -> {
      byte[] bytes = stored.get(key(workspace, attachment));
      if (bytes == null) {
        throw new IllegalStateException("arquivo não encontrado");
      }
      return bytes;
    });
  }

  @Override
  public Uni<Void> discard(WorkspaceId workspace, Attachment attachment) {
    return Uni.createFrom().item(() -> {
      String key = key(workspace, attachment);
      stored.remove(key);
      discarded.add(key);
      return null;
    });
  }

  static String key(WorkspaceId workspace, Attachment attachment) {
    return workspace.value() + "/" + attachment.card().value() + "/"
        + attachment.id().value();
  }
}
