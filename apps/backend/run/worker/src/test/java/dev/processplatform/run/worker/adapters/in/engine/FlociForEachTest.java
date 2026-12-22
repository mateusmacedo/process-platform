package dev.processplatform.run.worker.adapters.in.engine;

import static dev.processplatform.run.worker.FlociRuns.WAIT;
import static dev.processplatform.run.worker.FlociRuns.polled;
import static dev.processplatform.run.worker.FlociRuns.workspace;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import dev.processplatform.run.worker.FlociProfile;
import dev.processplatform.run.worker.FlociRuns;
import dev.processplatform.run.worker.adapters.in.queue.StartRequestedRoute;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.TestProfile;
import io.temporal.client.WorkflowClient;
import jakarta.inject.Inject;
import software.amazon.awssdk.services.dynamodb.DynamoDbAsyncClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.ScanRequest;
import software.amazon.awssdk.services.dynamodb.model.ScanResponse;

/**
 * Prova contra o Floci, o Temporal local e os serviços implantados: o "para
 * cada" de teto 2 sobre uma lista de 5 itens nunca deixa mais que 2 tarefas
 * de item abertas no {@code task}, abre o item seguinte quando um termina e,
 * no fim, deixa no {@code GET .../runs/{runId}} a lista dos valores de cada
 * item, alinhada com {@code null}, e segue para a etapa seguinte (ADR 0041).
 *
 * <p>
 * NOTE: o início entra direto na rota do teste, como o {@code board} o
 * publicaria; cada decisão vai pela API do {@code task} implantado, que a
 * leva ao worker implantado pela fila do {@code run}, e o workflow roda no
 * worker do teste, na fila de tarefas dele.
 */
@QuarkusTest
@TestProfile(FlociProfile.class)
@Tag("floci")
class FlociForEachTest {

  private static final ObjectMapper JSON = new ObjectMapper();
  private static final Duration HOPS = Duration.ofMinutes(2);
  private static final HttpClient HTTP = HttpClient.newBuilder()
      .connectTimeout(Duration.ofSeconds(10)).build();
  private static final String ORDER = "pedido";
  private static final String EACH = "fe";
  private static final String OPEN = "open";
  private static final int LIMIT = 2;
  private static final int ITEMS = 5;

  @Inject
  StartRequestedRoute start;

  @Inject
  DynamoDbAsyncClient dynamo;

  @Inject
  WorkflowClient client;

  /** Uma tarefa da execução como o {@code task} a gravou. */
  private record StoredTask(String taskId, String step, String state,
      int index) {

    boolean isOpenItem() {
      return EACH.equals(step) && OPEN.equals(state);
    }
  }

  private static String env(String name) {
    return System.getenv(name);
  }

  private List<StoredTask> tasksOf(String runId) {
    String prefix = "WS#" + workspace().value() + "#TASK#" + runId + ".";
    List<StoredTask> tasks = new ArrayList<>();
    Map<String, AttributeValue> next = null;
    do {
      ScanResponse page = dynamo.scan(ScanRequest.builder()
          .tableName(env("TASK_TABLE_NAME")).consistentRead(true)
          .filterExpression(
              "begins_with(pk, :prefix) and attribute_exists(form)")
          .expressionAttributeValues(
              Map.of(":prefix", AttributeValue.fromS(prefix)))
          .exclusiveStartKey(next).build()).join();
      page.items().forEach(item -> tasks.add(storedOf(item)));
      next = page.hasLastEvaluatedKey() ? page.lastEvaluatedKey() : null;
    } while (next != null && !next.isEmpty());
    return tasks;
  }

  private static StoredTask storedOf(Map<String, AttributeValue> item) {
    JsonNode form = readTree(item.get("form").s());
    return new StoredTask(item.get("taskId").s(), item.get("step").s(),
        item.get("state").s(), form.path("item").path("index").asInt(-1));
  }

  private static List<Integer> openItems(List<StoredTask> tasks) {
    List<Integer> indexes = new ArrayList<>();
    for (StoredTask task : tasks) {
      if (task.isOpenItem()) {
        indexes.add(task.index());
      }
    }
    indexes.sort(null);
    return indexes;
  }

  private static StoredTask openAt(List<StoredTask> tasks, String step,
      int index) {
    for (StoredTask task : tasks) {
      boolean wanted = task.step().equals(step) && task.index() == index
          && OPEN.equals(task.state());
      if (wanted) {
        return task;
      }
    }
    return null;
  }

  private List<StoredTask> waitForTasks(String runId,
      Predicate<List<StoredTask>> done) {
    return polled(() -> tasksOf(runId), done, HOPS);
  }

  /** Decide pela API do {@code task}, com a pessoa da prova. */
  private void complete(String taskId, Map<String, Object> values) {
    Map<String, Object> decision = new HashMap<>();
    decision.put("action", "complete");
    decision.put("values", values);
    HttpResponse<String> answer = send(HttpRequest
        .newBuilder(URI.create(env("TASK_BASE_URL") + "/v1/workspaces/"
            + workspace().value() + "/tasks/" + taskId + "/decisions"))
        .header("Content-Type", "application/json")
        .header("Idempotency-Key", UUID.randomUUID().toString())
        .POST(HttpRequest.BodyPublishers.ofString(writeJson(decision))));
    assertEquals(202, answer.statusCode(), answer.body());
  }

  /** A execução como o {@code GET .../runs/{runId}} do {@code run} a mostra. */
  private JsonNode shownRun(String runId) {
    HttpResponse<String> answer = send(HttpRequest.newBuilder(
        URI.create(env("RUN_BASE_URL") + "/v1/workspaces/"
            + workspace().value() + "/runs/" + runId))
        .GET());
    return answer.statusCode() == 200
        ? readTree(answer.body())
        : JSON.createObjectNode();
  }

  private static HttpResponse<String> send(HttpRequest.Builder request) {
    try {
      return HTTP.send(request.timeout(WAIT)
          .header("Authorization", "Bearer " + env("PROVE_ACCESS_TOKEN"))
          .build(), HttpResponse.BodyHandlers.ofString());
    } catch (IOException unreachable) {
      throw new UncheckedIOException(unreachable);
    } catch (InterruptedException interrupted) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException(interrupted);
    }
  }

  private static JsonNode readTree(String text) {
    try {
      return JSON.readTree(text);
    } catch (IOException unreadable) {
      throw new UncheckedIOException(unreadable);
    }
  }

  private static String writeJson(Object value) {
    try {
      return JSON.writeValueAsString(value);
    } catch (IOException unwritable) {
      throw new UncheckedIOException(unwritable);
    }
  }

  private static List<Double> numbersOf(JsonNode list) {
    List<Double> numbers = new ArrayList<>();
    list.forEach(item -> numbers.add(item.isNull() ? null : item.asDouble()));
    return numbers;
  }

  private static boolean waitsAtCheck(JsonNode run) {
    return "conferir".equals(run.at("/activations/0/step").asText())
        && run.at("/data/fe/values/nota").isArray();
  }

  @Test
  void keepsTwoItemTasksOpenUntilTheLastAndAlignsTheResult() {
    String runId = UUID.randomUUID().toString();
    try {
      start.deliver(FlociRuns.forEachStart(runId)).await().atMost(WAIT);
      StoredTask order = openAt(waitForTasks(runId,
          tasks -> openAt(tasks, ORDER, -1) != null), ORDER, -1);
      assertNotNull(order, "a tarefa da lista não chegou ao task");
      complete(order.taskId(),
          Map.of("f-itens", List.of("a", "b", "c", "d", "e")));

      List<StoredTask> first = waitForTasks(runId,
          tasks -> openItems(tasks).size() == LIMIT);
      assertEquals(List.of(0, 1), openItems(first));

      complete(openAt(first, EACH, 0).taskId(), Map.of("f-nota", 10));
      List<StoredTask> second = waitForTasks(runId,
          tasks -> openItems(tasks).equals(List.of(1, 2)));
      assertEquals(List.of(1, 2), openItems(second));

      for (int index = 1; index < ITEMS; index++) {
        int wanted = index;
        List<StoredTask> now = waitForTasks(runId,
            tasks -> openAt(tasks, EACH, wanted) != null);
        assertTrue(openItems(now).size() <= LIMIT,
            "mais de " + LIMIT + " itens abertos: " + openItems(now));
        Map<String, Object> values = index == 1
            ? Map.of()
            : Map.of("f-nota", (index + 1) * 10);
        complete(openAt(now, EACH, wanted).taskId(), values);
      }

      JsonNode finished = polled(() -> shownRun(runId),
          FlociForEachTest::waitsAtCheck, HOPS);
      assertEquals(Arrays.asList(10.0, null, 30.0, 40.0, 50.0),
          numbersOf(finished.at("/data/fe/values/nota")));
      assertEquals("conferir", finished.at("/activations/0/step").asText());
      assertEquals(List.of(), openItems(tasksOf(runId)));
    } finally {
      client.newUntypedWorkflowStub(runId).terminate("fim do flociTest");
    }
  }
}
