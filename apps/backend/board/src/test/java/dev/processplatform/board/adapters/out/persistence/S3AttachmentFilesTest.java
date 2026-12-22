package dev.processplatform.board.adapters.out.persistence;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.CompletableFuture;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import dev.processplatform.board.config.BoardConfig;
import dev.processplatform.board.core.domain.model.Attachment;
import dev.processplatform.board.core.domain.model.Attachment.StoredFile;
import dev.processplatform.board.core.domain.model.AttachmentContent;
import dev.processplatform.board.core.domain.model.AttachmentId;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.PersonId;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;
import software.amazon.awssdk.core.ResponseBytes;
import software.amazon.awssdk.core.async.AsyncRequestBody;
import software.amazon.awssdk.core.async.AsyncResponseTransformer;
import software.amazon.awssdk.services.s3.S3AsyncClient;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.DeleteObjectResponse;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectResponse;
import software.amazon.awssdk.services.s3.model.S3Exception;

class S3AttachmentFilesTest {

  private static final Instant NOW = Instant.parse("2026-12-05T12:00:00Z");
  private static final Duration PATIENCE = Duration.ofSeconds(5);
  private static final BoardConfig CONFIG = new Config("board-test",
      "board-attachments-test");
  private static final WorkspaceId WORKSPACE = new WorkspaceId("w-1");
  private static final byte[] QUOTE = "orçamento"
      .getBytes(StandardCharsets.UTF_8);
  private static final Attachment FILE = new Attachment(
      new AttachmentId("a-1"), new CardId("card-1"), "orcamento.txt",
      new StoredFile("text/plain", QUOTE.length), new PersonId("p-ana"), NOW);

  private final S3AsyncClient s3 = mock(S3AsyncClient.class);
  private final S3AttachmentFiles files = new S3AttachmentFiles(s3, CONFIG);

  private record Config(String tableName, String attachmentsBucket)
      implements
        BoardConfig {

    @Override
    public Duration capacityWaitTimeout() {
      return Duration.ofHours(24);
    }
  }

  private static <T> T await(Uni<T> pending) {
    return pending.await().atMost(PATIENCE);
  }

  @Test
  void storesTheFileUnderTheWorkspaceTheCardAndTheAttachment() {
    when(s3.putObject(any(PutObjectRequest.class), any(AsyncRequestBody.class)))
        .thenReturn(CompletableFuture
            .completedFuture(PutObjectResponse.builder().build()));

    await(files.store(WORKSPACE, FILE,
        new AttachmentContent("text/plain", QUOTE)));

    ArgumentCaptor<PutObjectRequest> sent = ArgumentCaptor
        .forClass(PutObjectRequest.class);
    ArgumentCaptor<AsyncRequestBody> body = ArgumentCaptor
        .forClass(AsyncRequestBody.class);
    verify(s3).putObject(sent.capture(), body.capture());
    assertEquals("board-attachments-test", sent.getValue().bucket());
    assertEquals("w-1/card-1/a-1", sent.getValue().key());
    assertEquals("text/plain", sent.getValue().contentType());
    assertEquals(QUOTE.length, body.getValue().contentLength().orElseThrow());
  }

  @Test
  @SuppressWarnings("unchecked")
  void readsTheContentOfTheFile() {
    ResponseBytes<GetObjectResponse> stored = ResponseBytes
        .fromByteArray(GetObjectResponse.builder().build(), QUOTE);
    when(s3.getObject(any(GetObjectRequest.class),
        any(AsyncResponseTransformer.class)))
        .thenReturn(CompletableFuture.completedFuture(stored));

    assertArrayEquals(QUOTE, await(files.read(WORKSPACE, FILE)));
    ArgumentCaptor<GetObjectRequest> sent = ArgumentCaptor
        .forClass(GetObjectRequest.class);
    verify(s3).getObject(sent.capture(), any(AsyncResponseTransformer.class));
    assertEquals("w-1/card-1/a-1", sent.getValue().key());
  }

  @Test
  @SuppressWarnings("unchecked")
  void failsTheReadOfAFileThatIsNotThere() {
    when(s3.getObject(any(GetObjectRequest.class),
        any(AsyncResponseTransformer.class)))
        .thenReturn(CompletableFuture
            .failedFuture(NoSuchKeyException.builder().message("no").build()));
    Uni<byte[]> reading = files.read(WORKSPACE, FILE);

    assertThrows(NoSuchKeyException.class, () -> await(reading));
  }

  @Test
  void discardsTheFile() {
    when(s3.deleteObject(any(DeleteObjectRequest.class))).thenReturn(
        CompletableFuture
            .completedFuture(DeleteObjectResponse.builder().build()));

    assertNull(await(files.discard(WORKSPACE, FILE)));
    ArgumentCaptor<DeleteObjectRequest> sent = ArgumentCaptor
        .forClass(DeleteObjectRequest.class);
    verify(s3).deleteObject(sent.capture());
    assertEquals("board-attachments-test", sent.getValue().bucket());
    assertEquals("w-1/card-1/a-1", sent.getValue().key());
  }

  @Test
  void neverFailsWhenTheFileIsNotDiscarded() {
    when(s3.deleteObject(any(DeleteObjectRequest.class))).thenReturn(
        CompletableFuture.failedFuture(S3Exception.builder()
            .message("indisponível").statusCode(503).build()));

    assertNull(await(files.discard(WORKSPACE, FILE)));
  }
}
