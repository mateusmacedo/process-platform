package dev.processplatform.task.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.equalTo;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.FileRules;
import dev.processplatform.task.adapters.out.persistence.InMemoryTaskFiles;
import dev.processplatform.task.adapters.out.s3.InMemoryTaskFileContents;
import dev.processplatform.task.core.domain.model.TaskAssignee;
import dev.processplatform.task.core.domain.model.TaskForm;
import dev.processplatform.task.core.domain.model.TaskForm.FieldType;
import dev.processplatform.task.core.domain.model.TaskForm.FormField;
import dev.processplatform.task.core.domain.model.TaskForm.Resolution;
import dev.processplatform.task.core.domain.model.TaskForm.StepKind;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;
import io.restassured.http.ContentType;
import io.restassured.response.Response;
import jakarta.inject.Inject;

@QuarkusTest
@TestSecurity(user = "sub-ana")
@OidcSecurity(claims = {@Claim(key = "iss", value = "https://issuer.test/pool"),
    @Claim(key = "sub", value = "sub-ana")})
class TaskFilesResourceTest extends ResourceTestBase {

  private static final String TASK = TASKS + "/r-1.token-1";
  private static final String FILES = TASK + "/files";
  private static final byte[] CONTENT = {1, 2, 3};

  @Inject
  InMemoryTaskFiles files;

  @Inject
  InMemoryTaskFileContents contents;

  @BeforeEach
  void openATaskWithAFileField() {
    files.clear();
    contents.clear();
    TaskForm form = new TaskForm(StepKind.TASK, Resolution.COMPLETE, List.of(),
        List.of(),
        List.of(new FormField("f-file", "Contrato", FieldType.FILE, true,
            List.of(), Optional.empty(), Optional.empty(), Optional.empty(),
            List.of(), Optional.of(new FileRules(List.of("pdf"), 10)))),
        Map.of());
    store("token-1", "b-1", form, 0, TaskAssignee.anyone(), Optional.empty());
  }

  private static Response send(String key, String name, String content) {
    return given().header("Idempotency-Key", key)
        .contentType(ContentType.JSON)
        .body(Map.of("fieldId", "f-file", "name", name, "content", content))
        .when().post(FILES);
  }

  private static String base64(byte[] bytes) {
    return Base64.getEncoder().encodeToString(bytes);
  }

  @Test
  void showsWhatTheFileFieldAccepts() {
    given().when().get(TASK).then().statusCode(200)
        .body("fields[0].type", equalTo("file"))
        .body("fields[0].file.types[0]", equalTo("pdf"))
        .body("fields[0].file.maxBytes", equalTo(10));
  }

  @Test
  void sendsDecidesAndDownloadsTheFile() {
    Response sent = send("k-1", "Orçamento.pdf", base64(CONTENT));
    sent.then().statusCode(201).body("fieldId", equalTo("f-file"))
        .body("name", equalTo("Orçamento.pdf"))
        .body("mediaType", equalTo("application/pdf"))
        .body("size", equalTo(3));
    String fileId = sent.path("fileId");
    assertEquals(fileId,
        send("k-1", "Orçamento.pdf", base64(CONTENT)).path("fileId"));
    given().when().get(FILES + "/" + fileId + "/content").then()
        .statusCode(404);

    given().header("Idempotency-Key", "k-decide")
        .contentType(ContentType.JSON)
        .body(Map.of("action", "complete", "values",
            Map.of("f-file", fileId)))
        .when().post(TASK + "/decisions").then().statusCode(202);

    given().when().get(TASK).then()
        .body("decision.values.'f-file'.name", equalTo("Orçamento.pdf"))
        .body("decision.values.'f-file'.taskId", equalTo("r-1.token-1"));
    Response download = given().when()
        .get(FILES + "/" + fileId + "/content");
    download.then().statusCode(200)
        .header("Content-Type", containsString("application/octet-stream"))
        .header("Content-Disposition",
            containsString("filename*=UTF-8''Or%C3%A7amento.pdf"))
        .header("X-Content-Type-Options", "nosniff")
        .header("Cache-Control", "no-store");
    assertArrayEquals(CONTENT, download.asByteArray());
  }

  @Test
  void refusesWhatCannotBeStored() {
    send("k-1", "a.pdf", "não é base64").then().statusCode(400)
        .body("error.code", equalTo("invalid_input"));
    send("k-2", "a.exe", base64(CONTENT)).then().statusCode(400)
        .body("error.code", equalTo("file_type_not_accepted"));
    send("k-3", "a.pdf", base64(new byte[11])).then().statusCode(413)
        .body("error.code", equalTo("file_too_large"));
    send("k-4", "a.pdf", base64(CONTENT)).then().statusCode(201);
    send("k-4", "b.pdf", base64(CONTENT)).then().statusCode(409)
        .body("error.code", equalTo("idempotency_key_reused"));
    for (int index = 0; index < 49; index++) {
      send("n-" + index, "a.pdf", base64(CONTENT)).then().statusCode(201);
    }
    send("k-last", "a.pdf", base64(CONTENT)).then().statusCode(409)
        .body("error.code", equalTo("too_many_files"));
  }
}
