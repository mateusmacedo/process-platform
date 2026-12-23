package dev.processplatform.task.floci;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import dev.processplatform.task.core.domain.model.FileLocation;
import dev.processplatform.task.core.domain.model.PersonId;
import dev.processplatform.task.core.domain.model.TaskFile;
import dev.processplatform.task.core.domain.model.TaskId;
import dev.processplatform.task.core.domain.model.WorkspaceId;
import dev.processplatform.task.core.domain.port.out.TaskFileContents;
import dev.processplatform.task.core.domain.port.out.TaskFiles;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.TestProfile;
import jakarta.inject.Inject;
import software.amazon.awssdk.services.dynamodb.DynamoDbAsyncClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.s3.S3AsyncClient;

@QuarkusTest
@TestProfile(FlociProfile.class)
@Tag("floci")
class FlociTaskFilesTest {

  private static final Duration PATIENCE = Duration.ofSeconds(30);
  private static final byte[] CONTENT = {1, 2, 3};

  private final WorkspaceId workspace = new WorkspaceId(
      "w-floci-" + UUID.randomUUID());
  private final TaskId task = new TaskId("r.t");
  private final FileLocation location = new FileLocation(workspace, task,
      "f-1");

  @Inject
  TaskFiles files;

  @Inject
  TaskFileContents contents;

  @Inject
  DynamoDbAsyncClient dynamo;

  @Inject
  S3AsyncClient s3;

  @AfterEach
  void removeWhatTheTestWrote() {
    String partition = "WS#" + workspace.value() + "#TASK#" + task.value();
    for (String sortKey : List.of("FILE#f-1", "FILES")) {
      dynamo.deleteItem(delete -> delete.tableName(FlociProfile.TABLE)
          .key(Map.of("pk", AttributeValue.fromS(partition), "sk",
              AttributeValue.fromS(sortKey))))
          .join();
    }
    s3.deleteObject(delete -> delete.bucket(FlociProfile.BUCKET)
        .key(keyOfLocation())).join();
  }

  private String keyOfLocation() {
    return workspace.value() + "/" + task.value() + "/" + location.fileId();
  }

  private String status() {
    return s3.getObjectTagging(request -> request.bucket(FlociProfile.BUCKET)
        .key(keyOfLocation())).join().tagSet().get(0).value();
  }

  @Test
  void recordsTheFileOnceAndReadsItBack() {
    TaskFile file = new TaskFile(location, "f-contract", "a.pdf",
        "application/pdf", CONTENT.length, new PersonId("p-floci"), "hash",
        Instant.now().plus(7, ChronoUnit.DAYS).truncatedTo(ChronoUnit.SECONDS));

    assertTrue(files.add(file).await().atMost(PATIENCE));
    assertFalse(files.add(file).await().atMost(PATIENCE));

    assertEquals(List.of(file),
        files.of(workspace, task).await().atMost(PATIENCE));
  }

  @Test
  void storingAgainLeavesTheKeptObjectAsItIs() {
    contents.store(location, CONTENT).await().atMost(PATIENCE);
    contents.keep(location).await().atMost(PATIENCE);

    contents.store(location, new byte[]{9}).await().atMost(PATIENCE);

    assertEquals("kept", status());
    assertArrayEquals(CONTENT,
        contents.read(location).await().atMost(PATIENCE));
  }

  @Test
  void storesTheContentAsPendingAndChangesItsStatus() {
    contents.store(location, CONTENT).await().atMost(PATIENCE);
    assertEquals("pending", status());

    contents.keep(location).await().atMost(PATIENCE);
    assertEquals("kept", status());

    contents.release(location).await().atMost(PATIENCE);
    assertEquals("pending", status());
    assertArrayEquals(CONTENT,
        contents.read(location).await().atMost(PATIENCE));
  }
}
