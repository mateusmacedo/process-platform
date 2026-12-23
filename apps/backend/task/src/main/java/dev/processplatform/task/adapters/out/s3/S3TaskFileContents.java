package dev.processplatform.task.adapters.out.s3;

import java.time.Duration;

import org.jboss.logging.Logger;

import dev.processplatform.task.config.TaskConfig;
import dev.processplatform.task.core.domain.model.FileLocation;
import dev.processplatform.task.core.domain.port.out.TaskFileContents;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import software.amazon.awssdk.core.ResponseBytes;
import software.amazon.awssdk.core.async.AsyncRequestBody;
import software.amazon.awssdk.core.async.AsyncResponseTransformer;
import software.amazon.awssdk.services.s3.S3AsyncClient;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.S3Exception;
import software.amazon.awssdk.services.s3.model.Tag;
import software.amazon.awssdk.services.s3.model.Tagging;

/**
 * O conteúdo dos arquivos no S3, na chave {@code <workspace>/<tarefa>/<id>}. A
 * etiqueta {@code status} diz ao ciclo de vida do bucket o que pode vencer.
 */
@ApplicationScoped
public class S3TaskFileContents implements TaskFileContents {

  private static final String STATUS = "status";
  private static final String PENDING = "pending";
  private static final String KEPT = "kept";
  private static final int PRECONDITION_FAILED = 412;
  private static final int CONFLICT = 409;
  private static final int CONFLICT_RETRIES = 2;
  private static final Duration CONFLICT_BACKOFF = Duration.ofMillis(100);
  private static final Logger LOG = Logger.getLogger(S3TaskFileContents.class);

  private final S3AsyncClient s3;
  private final String bucket;

  S3TaskFileContents(S3AsyncClient s3, TaskConfig config) {
    this.s3 = s3;
    this.bucket = config.filesBucket();
  }

  // NOTE: o 409 é o S3 recusando dois envios simultâneos da mesma chave, e a
  // documentação dele manda repetir.
  // WHY: a repetição de um envio não pode regravar o objeto, porque ele pode
  // já estar mantido por uma decisão e voltaria a status=pending, que o ciclo
  // de vida do bucket apaga.
  @Override
  public Uni<Void> store(FileLocation location, byte[] content) {
    PutObjectRequest request = PutObjectRequest.builder().bucket(bucket)
        .key(keyOf(location)).tagging(tagging(PENDING)).ifNoneMatch("*")
        .build();
    return Uni.createFrom()
        .completionStage(() -> s3.putObject(request,
            AsyncRequestBody.fromBytes(content)))
        .onFailure(failure -> answered(failure, CONFLICT)).retry()
        .withBackOff(CONFLICT_BACKOFF).atMost(CONFLICT_RETRIES)
        .replaceWithVoid()
        .onFailure(failure -> answered(failure, PRECONDITION_FAILED))
        .recoverWithNull().replaceWithVoid();
  }

  private static boolean answered(Throwable failure, int status) {
    return failure instanceof S3Exception refusal
        && refusal.statusCode() == status;
  }

  @Override
  public Uni<Void> keep(FileLocation location) {
    return tag(location, KEPT);
  }

  @Override
  public Uni<Void> release(FileLocation location) {
    return tag(location, PENDING).onFailure()
        .invoke(failure -> LOG.warnf(failure,
            "task_file_not_released bucket=%s key=%s", bucket,
            keyOf(location)));
  }

  @Override
  public Uni<byte[]> read(FileLocation location) {
    GetObjectRequest request = GetObjectRequest.builder().bucket(bucket)
        .key(keyOf(location)).build();
    return Uni.createFrom()
        .completionStage(() -> s3.getObject(request,
            AsyncResponseTransformer.toBytes()))
        .map(ResponseBytes::asByteArray);
  }

  private Uni<Void> tag(FileLocation location, String status) {
    return Uni.createFrom()
        .completionStage(() -> s3.putObjectTagging(request -> request
            .bucket(bucket).key(keyOf(location)).tagging(tagging(status))))
        .replaceWithVoid();
  }

  private static Tagging tagging(String status) {
    return Tagging.builder()
        .tagSet(Tag.builder().key(STATUS).value(status).build()).build();
  }

  static String keyOf(FileLocation location) {
    return location.workspace().value() + "/" + location.task().value() + "/"
        + location.fileId();
  }
}
