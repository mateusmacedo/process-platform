package dev.processplatform.board.core.application.service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import dev.processplatform.board.core.domain.model.Attachment;
import dev.processplatform.board.core.domain.model.AttachmentContent;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.port.out.AttachmentFiles;
import io.smallrye.mutiny.Uni;

/**
 * Segue o contrato da porta: os arquivos pelo workspace, pelo cartão e pelo
 * anexo; a leitura do que não existe falha, e o descarte nunca falha.
 */
public class InMemoryAttachmentFiles implements AttachmentFiles {

  private final Map<String, byte[]> stored = new LinkedHashMap<>();
  private final List<String> discarded = new ArrayList<>();
  private boolean unavailable;

  public void clear() {
    stored.clear();
    discarded.clear();
    unavailable = false;
  }

  /** O armazenamento passa a recusar a gravação. */
  public void goDown() {
    unavailable = true;
  }

  public boolean has(WorkspaceId workspace, Attachment attachment) {
    return stored.containsKey(key(workspace, attachment));
  }

  public byte[] get(WorkspaceId workspace, Attachment attachment) {
    return stored.get(key(workspace, attachment));
  }

  public void put(WorkspaceId workspace, Attachment attachment,
      byte[] content) {
    stored.put(key(workspace, attachment), content.clone());
  }

  public List<String> discarded() {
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
      put(workspace, attachment, content.bytes());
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
      return bytes.clone();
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
