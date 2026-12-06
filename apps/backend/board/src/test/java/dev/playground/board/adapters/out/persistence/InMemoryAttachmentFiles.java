package dev.playground.board.adapters.out.persistence;

import dev.playground.board.core.domain.model.Attachment;
import dev.playground.board.core.domain.model.AttachmentContent;
import dev.playground.board.core.domain.model.WorkspaceId;
import dev.playground.board.core.domain.port.out.AttachmentFiles;
import io.quarkus.test.Mock;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Segue o contrato da porta (o arquivo pela chave do workspace, do cartão e
 * do anexo; o descarte nunca falha); a gravação de verdade é testada no
 * adaptador do S3.
 */
@Mock
@ApplicationScoped
public class InMemoryAttachmentFiles implements AttachmentFiles {

  private final Map<String, byte[]> stored = new ConcurrentHashMap<>();

  public void clear() {
    stored.clear();
  }

  public boolean has(WorkspaceId workspace, Attachment attachment) {
    return stored.containsKey(S3AttachmentFiles.keyOf(workspace, attachment));
  }

  public void put(WorkspaceId workspace, Attachment attachment,
      byte[] content) {
    stored.put(S3AttachmentFiles.keyOf(workspace, attachment),
        content.clone());
  }

  @Override
  public Uni<Void> store(WorkspaceId workspace, Attachment attachment,
      AttachmentContent content) {
    return Uni.createFrom().item(() -> {
      put(workspace, attachment, content.bytes());
      return null;
    });
  }

  @Override
  public Uni<byte[]> read(WorkspaceId workspace, Attachment attachment) {
    return Uni.createFrom().item(() -> {
      byte[] content = stored
          .get(S3AttachmentFiles.keyOf(workspace, attachment));
      if (content == null) {
        throw new IllegalStateException("arquivo não encontrado");
      }
      return content.clone();
    });
  }

  @Override
  public Uni<Void> discard(WorkspaceId workspace, Attachment attachment) {
    return Uni.createFrom().item(() -> {
      stored.remove(S3AttachmentFiles.keyOf(workspace, attachment));
      return null;
    });
  }
}
