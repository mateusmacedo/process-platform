package dev.processplatform.task.adapters.out.s3;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import dev.processplatform.outbox.WriteDisputeLines;
import dev.processplatform.task.config.TaskConfig;
import dev.processplatform.task.core.domain.model.FileLocation;
import dev.processplatform.task.core.domain.model.TaskId;
import dev.processplatform.task.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.groups.UniAwait;
import software.amazon.awssdk.core.ResponseBytes;
import software.amazon.awssdk.core.async.AsyncRequestBody;
import software.amazon.awssdk.core.async.AsyncResponseTransformer;
import software.amazon.awssdk.services.s3.S3AsyncClient;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectResponse;
import software.amazon.awssdk.services.s3.model.PutObjectTaggingRequest;
import software.amazon.awssdk.services.s3.model.PutObjectTaggingResponse;
import software.amazon.awssdk.services.s3.model.S3Exception;

class S3TaskFileContentsTest {

  private static final Duration PATIENCE = Duration.ofSeconds(5);
  private static final FileLocation LOCATION = new FileLocation(
      new WorkspaceId("w-1"), new TaskId("r.t"), "f-1");

  private final S3AsyncClient s3 = mock(S3AsyncClient.class);
  private final S3TaskFileContents contents = new S3TaskFileContents(s3,
      config());

  private static TaskConfig config() {
    TaskConfig config = mock(TaskConfig.class);
    when(config.filesBucket()).thenReturn("files");
    return config;
  }

  @Test
  void storesTheObjectAsPending() {
    when(s3.putObject(any(PutObjectRequest.class),
        any(AsyncRequestBody.class))).thenReturn(CompletableFuture
            .completedFuture(PutObjectResponse.builder().build()));

    contents.store(LOCATION, new byte[]{1}).await().atMost(PATIENCE);

    ArgumentCaptor<PutObjectRequest> request = ArgumentCaptor
        .forClass(PutObjectRequest.class);
    verify(s3).putObject(request.capture(), any(AsyncRequestBody.class));
    assertEquals("files", request.getValue().bucket());
    assertEquals("w-1/r.t/f-1", request.getValue().key());
    assertEquals("status=pending", request.getValue().tagging());
    assertEquals("*", request.getValue().ifNoneMatch());
  }

  @Test
  void takesAnObjectThatIsAlreadyThereAsStored() {
    refusePutWith(412);

    assertDoesNotThrow(() -> contents.store(LOCATION, new byte[]{1}).await()
        .atMost(PATIENCE));
  }

  @Test
  void keepsAnyOtherRefusalOfThePutAsAFailure() {
    refusePutWith(403);

    UniAwait<Void> stored = contents.store(LOCATION, new byte[]{1})
        .await();

    assertThrows(RuntimeException.class,
        () -> stored.atMost(PATIENCE));
  }

  @Test
  void keepsAFailureThatIsNotAnAnswerOfTheBucket() {
    when(s3.putObject(any(PutObjectRequest.class),
        any(AsyncRequestBody.class))).thenReturn(
            CompletableFuture.failedFuture(new IllegalStateException("fora")));

    UniAwait<Void> stored = contents.store(LOCATION, new byte[]{1})
        .await();

    assertThrows(IllegalStateException.class,
        () -> stored.atMost(PATIENCE));
  }

  @Test
  void repeatsThePutThatConflictedWithAnother() {
    answerPuts(refusal(409), stored());

    assertDoesNotThrow(() -> contents.store(LOCATION, new byte[]{1}).await()
        .atMost(PATIENCE));
    verifyPuts(2);
  }

  @Test
  void takesTheObjectFoundAfterAConflictAsStored() {
    answerPuts(refusal(409), refusal(412));

    assertDoesNotThrow(() -> contents.store(LOCATION, new byte[]{1}).await()
        .atMost(PATIENCE));
    verifyPuts(2);
  }

  @Test
  void givesUpAfterTwoRepetitionsOfAConflict() {
    answerPuts(refusal(409), refusal(409), refusal(409));

    UniAwait<Void> stored = contents.store(LOCATION, new byte[]{1})
        .await();

    S3Exception failure = assertThrows(S3Exception.class,
        () -> stored.atMost(PATIENCE));
    assertEquals(409, failure.statusCode());
    verifyPuts(3);
  }

  @Test
  void tellsThePutItRepeatedAndTheOneItGaveUp() {
    WriteDisputeLines disputes = mock(WriteDisputeLines.class);
    S3TaskFileContents told = new S3TaskFileContents(s3, config(), disputes);
    Map<String, String> ids = Map.of("workspaceId", "w-1", "taskId", "r.t",
        "fileId", "f-1", "bucket", "files");

    answerPuts(refusal(409), refusal(412));
    told.store(LOCATION, new byte[]{1}).await().atMost(PATIENCE);
    answerPuts(refusal(409), refusal(409), refusal(409));
    UniAwait<Void> stored = told.store(LOCATION, new byte[]{1}).await();
    assertThrows(S3Exception.class, () -> stored.atMost(PATIENCE));

    verify(disputes).ended(ids, 2, false);
    verify(disputes).ended(ids, 3, true);
  }

  @Test
  @SuppressWarnings("unchecked")
  void keepsTheFailureToReleaseAsAFailure() {
    when(s3.putObjectTagging(any(Consumer.class))).thenReturn(
        CompletableFuture.failedFuture(new IllegalStateException("fora")));

    UniAwait<Void> released = contents.release(LOCATION).await();

    assertThrows(IllegalStateException.class,
        () -> released.atMost(PATIENCE));
  }

  private static CompletableFuture<PutObjectResponse> refusal(int status) {
    return CompletableFuture
        .failedFuture(S3Exception.builder().statusCode(status).build());
  }

  private static CompletableFuture<PutObjectResponse> stored() {
    return CompletableFuture
        .completedFuture(PutObjectResponse.builder().build());
  }

  @SafeVarargs
  private void answerPuts(CompletableFuture<PutObjectResponse> first,
      CompletableFuture<PutObjectResponse>... rest) {
    when(s3.putObject(any(PutObjectRequest.class),
        any(AsyncRequestBody.class))).thenReturn(first, rest);
  }

  private void verifyPuts(int expected) {
    verify(s3, times(expected))
        .putObject(any(PutObjectRequest.class), any(AsyncRequestBody.class));
  }

  private void refusePutWith(int status) {
    when(s3.putObject(any(PutObjectRequest.class),
        any(AsyncRequestBody.class)))
        .thenReturn(CompletableFuture.failedFuture(
            S3Exception.builder().statusCode(status).build()));
  }

  @Test
  @SuppressWarnings("unchecked")
  void changesTheStatusTagWhenTheFileIsKeptOrReleased() {
    ArgumentCaptor<Consumer<PutObjectTaggingRequest.Builder>> request = ArgumentCaptor
        .forClass(Consumer.class);
    when(s3.putObjectTagging(any(Consumer.class)))
        .thenReturn(CompletableFuture.completedFuture(
            PutObjectTaggingResponse.builder().build()));

    contents.keep(LOCATION).await().atMost(PATIENCE);
    contents.release(LOCATION).await().atMost(PATIENCE);

    verify(s3, times(2))
        .putObjectTagging(request.capture());
    assertEquals("kept", statusOf(request.getAllValues().get(0)));
    assertEquals("pending", statusOf(request.getAllValues().get(1)));
  }

  private static String statusOf(
      Consumer<PutObjectTaggingRequest.Builder> request) {
    PutObjectTaggingRequest.Builder builder = PutObjectTaggingRequest
        .builder();
    request.accept(builder);
    PutObjectTaggingRequest built = builder.build();
    assertEquals("w-1/r.t/f-1", built.key());
    return built.tagging().tagSet().get(0).value();
  }

  @Test
  @SuppressWarnings("unchecked")
  void readsTheObject() {
    when(s3.getObject(any(GetObjectRequest.class),
        any(AsyncResponseTransformer.class)))
        .thenReturn(CompletableFuture.completedFuture(ResponseBytes
            .fromByteArray(GetObjectResponse.builder().build(),
                new byte[]{7})));

    assertArrayEquals(new byte[]{7},
        contents.read(LOCATION).await().atMost(PATIENCE));
  }
}
