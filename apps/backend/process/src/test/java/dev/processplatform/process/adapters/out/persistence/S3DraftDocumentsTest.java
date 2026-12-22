package dev.processplatform.process.adapters.out.persistence;

import static dev.processplatform.process.adapters.out.persistence.MockedDynamo.WS;
import static dev.processplatform.process.adapters.out.persistence.MockedDynamo.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;
import java.util.concurrent.CompletableFuture;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import dev.processplatform.process.adapters.in.rest.Documents;
import dev.processplatform.process.core.domain.model.DraftRevisionId;
import dev.processplatform.process.core.domain.model.ProcessDocument;
import dev.processplatform.process.core.domain.model.ProcessId;
import dev.processplatform.process.graph.domain.model.Graph;
import io.smallrye.mutiny.Uni;
import software.amazon.awssdk.core.ResponseBytes;
import software.amazon.awssdk.core.async.AsyncRequestBody;
import software.amazon.awssdk.core.async.AsyncResponseTransformer;
import software.amazon.awssdk.services.s3.S3AsyncClient;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectResponse;

class S3DraftDocumentsTest {

  private static final ProcessId ID = new ProcessId("p-1");
  private static final DraftRevisionId REVISION = new DraftRevisionId("r-1");

  private final S3AsyncClient s3 = mock(S3AsyncClient.class);
  private S3DraftDocuments drafts;

  @BeforeEach
  void connect() {
    drafts = new S3DraftDocuments(s3, new DraftsBucket("drafts-test"));
  }

  @Test
  void writesTheDocumentUnderTheKeyOfTheRevisionId() {
    when(s3.putObject(any(PutObjectRequest.class),
        any(AsyncRequestBody.class))).thenReturn(CompletableFuture
            .completedFuture(PutObjectResponse.builder().build()));

    await(drafts.put(WS, ID, REVISION,
        new ProcessDocument(Graph.empty(), "{\"version\":2}")));

    ArgumentCaptor<PutObjectRequest> sent = ArgumentCaptor
        .forClass(PutObjectRequest.class);
    verify(s3).putObject(sent.capture(), any(AsyncRequestBody.class));
    assertEquals("drafts-test", sent.getValue().bucket());
    assertEquals("w-1/p-1/revisions/r-1.json", sent.getValue().key());
    assertEquals("application/json", sent.getValue().contentType());
  }

  @Test
  @SuppressWarnings("unchecked")
  void readsTheDocumentAndItsGraphBack() {
    answersWith(Documents.VALID);

    ProcessDocument document = await(drafts.find(WS, ID, REVISION));

    assertEquals(Documents.VALID, document.json());
    assertEquals(3, document.graph().nodes().size());
    ArgumentCaptor<GetObjectRequest> sent = ArgumentCaptor
        .forClass(GetObjectRequest.class);
    verify(s3).getObject(sent.capture(),
        any(AsyncResponseTransformer.class));
    assertEquals("w-1/p-1/revisions/r-1.json", sent.getValue().key());
  }

  @Test
  void failsOnAStoredObjectThatIsNotJson() {
    answersWith("não é json");
    Uni<ProcessDocument> reading = drafts.find(WS, ID, REVISION);

    assertThrows(IllegalStateException.class, () -> await(reading));
  }

  @SuppressWarnings("unchecked")
  private void answersWith(String body) {
    when(s3.getObject(any(GetObjectRequest.class),
        any(AsyncResponseTransformer.class)))
        .thenReturn(CompletableFuture.completedFuture(ResponseBytes
            .fromByteArray(GetObjectResponse.builder().build(),
                body.getBytes(StandardCharsets.UTF_8))));
  }
}
