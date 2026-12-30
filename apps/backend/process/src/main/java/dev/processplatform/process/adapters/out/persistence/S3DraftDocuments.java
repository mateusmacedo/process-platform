package dev.processplatform.process.adapters.out.persistence;

import java.nio.charset.StandardCharsets;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import dev.processplatform.process.adapters.in.rest.ProcessDocuments;
import dev.processplatform.process.core.domain.model.DraftRevisionId;
import dev.processplatform.process.core.domain.model.ProcessDocument;
import dev.processplatform.process.core.domain.model.ProcessId;
import dev.processplatform.process.core.domain.model.WorkspaceId;
import dev.processplatform.process.core.domain.port.out.DraftDocuments;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import org.jboss.logging.Logger;
import software.amazon.awssdk.core.async.AsyncRequestBody;
import software.amazon.awssdk.core.async.AsyncResponseTransformer;
import software.amazon.awssdk.services.s3.S3AsyncClient;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;

/**
 * NOTE: o documento de cada revisão é um objeto do bucket dos rascunhos, com a
 * chave {@code <workspace>/<processo>/revisions/<id da revisão>.json}, que
 * começa pelo workspace como toda chave de dado (ADR 0033). A chave leva o id
 * da revisão, e não o número: dois pedidos que gravam ao mesmo tempo sobre a
 * mesma revisão têm ids diferentes e nunca sobrescrevem o objeto um do outro;
 * o que perde a corrida do ponteiro fica órfão.
 *
 * <p>
 * WHY: quem lê o documento de volta usa o mesmo mapeador da rota, a única
 * leitura do formato do editor.
 */
@ApplicationScoped
public class S3DraftDocuments implements DraftDocuments {

  private static final String CONTENT_TYPE = "application/json";
  private static final ObjectMapper JSON = new ObjectMapper();
  private static final Logger LOG = Logger.getLogger(S3DraftDocuments.class);

  private final S3AsyncClient s3;
  private final String bucket;

  S3DraftDocuments(S3AsyncClient s3, DraftsBucket bucket) {
    this.s3 = s3;
    this.bucket = bucket.value();
  }

  @Override
  public Uni<Void> put(WorkspaceId workspace, ProcessId id,
      DraftRevisionId revision, ProcessDocument document) {
    PutObjectRequest request = PutObjectRequest.builder().bucket(bucket)
        .key(keyOf(workspace, id, revision)).contentType(CONTENT_TYPE)
        .build();
    return Uni.createFrom()
        .completionStage(() -> s3.putObject(request,
            AsyncRequestBody.fromString(document.json(),
                StandardCharsets.UTF_8)))
        .replaceWithVoid();
  }

  @Override
  public Uni<ProcessDocument> find(WorkspaceId workspace, ProcessId id,
      DraftRevisionId revision) {
    GetObjectRequest request = GetObjectRequest.builder().bucket(bucket)
        .key(keyOf(workspace, id, revision)).build();
    return Uni.createFrom()
        .completionStage(() -> s3.getObject(request,
            AsyncResponseTransformer.toBytes()))
        .map(bytes -> read(bytes.asUtf8String()));
  }

  /**
   * NOTE: a falha deixa um objeto que nada cita; a linha é o único rastro dele.
   */
  @Override
  public Uni<Void> remove(WorkspaceId workspace, ProcessId id,
      DraftRevisionId revision) {
    DeleteObjectRequest request = DeleteObjectRequest.builder().bucket(bucket)
        .key(keyOf(workspace, id, revision)).build();
    return Uni.createFrom()
        .completionStage(() -> s3.deleteObject(request)).replaceWithVoid()
        .onFailure()
        .invoke(failure -> LOG.warnf(
            "Orphan draft document kept workspaceId=%s processId=%s"
                + " revisionId=%s error=%s",
            workspace.value(), id.value(), revision.value(),
            failure.getClass().getSimpleName()));
  }

  static String keyOf(WorkspaceId workspace, ProcessId id,
      DraftRevisionId revision) {
    return workspace.value() + "/" + id.value() + "/revisions/"
        + revision.value() + ".json";
  }

  private static ProcessDocument read(String json) {
    try {
      return new ProcessDocument(
          ProcessDocuments.graphOf(JSON.readTree(json)), json);
    } catch (JsonProcessingException unreadable) {
      throw new IllegalStateException("documento gravado ilegível",
          unreadable);
    }
  }
}
