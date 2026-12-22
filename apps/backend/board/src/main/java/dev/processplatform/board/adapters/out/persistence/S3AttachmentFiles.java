package dev.processplatform.board.adapters.out.persistence;

import org.jboss.logging.Logger;

import dev.processplatform.board.config.BoardConfig;
import dev.processplatform.board.core.domain.model.Attachment;
import dev.processplatform.board.core.domain.model.AttachmentContent;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.port.out.AttachmentFiles;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import software.amazon.awssdk.core.ResponseBytes;
import software.amazon.awssdk.core.async.AsyncRequestBody;
import software.amazon.awssdk.core.async.AsyncResponseTransformer;
import software.amazon.awssdk.services.s3.S3AsyncClient;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;

/**
 * NOTE: o arquivo do anexo é um objeto do bucket do serviço, com a chave
 * {@code <workspace>/<cartão>/<anexo>}, que começa pelo workspace como toda
 * chave de dado (ADR 0033). O bucket, da camada de dados, é cifrado e
 * versionado: o objeto apagado continua recuperável pelo prazo dele.
 */
@ApplicationScoped
public class S3AttachmentFiles implements AttachmentFiles {

  private static final Logger LOG = Logger.getLogger(S3AttachmentFiles.class);

  private final S3AsyncClient s3;
  private final String bucket;

  S3AttachmentFiles(S3AsyncClient s3, BoardConfig config) {
    this.s3 = s3;
    this.bucket = config.attachmentsBucket();
  }

  @Override
  public Uni<Void> store(WorkspaceId workspace, Attachment attachment,
      AttachmentContent content) {
    PutObjectRequest request = PutObjectRequest.builder().bucket(bucket)
        .key(keyOf(workspace, attachment)).contentType(content.mediaType())
        .build();
    return Uni.createFrom()
        .completionStage(() -> s3.putObject(request,
            AsyncRequestBody.fromBytes(content.bytes())))
        .replaceWithVoid();
  }

  @Override
  public Uni<byte[]> read(WorkspaceId workspace, Attachment attachment) {
    GetObjectRequest request = GetObjectRequest.builder().bucket(bucket)
        .key(keyOf(workspace, attachment)).build();
    return Uni.createFrom()
        .completionStage(() -> s3.getObject(request,
            AsyncResponseTransformer.toBytes()))
        .map(ResponseBytes::asByteArray);
  }

  @Override
  public Uni<Void> discard(WorkspaceId workspace, Attachment attachment) {
    String key = keyOf(workspace, attachment);
    DeleteObjectRequest request = DeleteObjectRequest.builder().bucket(bucket)
        .key(key).build();
    return Uni.createFrom().completionStage(() -> s3.deleteObject(request))
        .replaceWithVoid().onFailure()
        .invoke(failure -> LOG.warnf(failure,
            "attachment_file_not_discarded bucket=%s key=%s", bucket, key))
        .onFailure().recoverWithNull();
  }

  static String keyOf(WorkspaceId workspace, Attachment attachment) {
    return workspace.value() + "/" + attachment.card().value() + "/"
        + attachment.id().value();
  }
}
