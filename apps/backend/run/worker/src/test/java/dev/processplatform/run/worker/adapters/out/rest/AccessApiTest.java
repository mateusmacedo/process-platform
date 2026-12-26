package dev.processplatform.run.worker.adapters.out.rest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Duration;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import dev.processplatform.run.worker.adapters.out.rest.DirectoryReferences.Reference;
import dev.processplatform.run.worker.adapters.out.rest.DirectoryResolutions.Resolution;
import io.smallrye.mutiny.groups.UniAwait;
import io.vertx.core.Vertx;
import jakarta.ws.rs.WebApplicationException;

class AccessApiTest {

  private static final Duration WAIT = Duration.ofSeconds(5);
  // NOTE: sem trace em andamento, o cliente não chega a usar o Vert.x.
  private static final Vertx UNTRACED = null;
  private static final DirectoryReferences MANAGER = new DirectoryReferences(
      List.of(new Reference("position", List.of("Gestor"), "p-ana")));

  private final ObjectMapper json = new ObjectMapper();
  private final FakeAccess access = new FakeAccess();
  private final AccessApi api = new AccessApi(access, UNTRACED);

  @Test
  void asksTheDirectoryOfTheWorkspaceWithTheIdOfTheOperation() {
    Resolution boss = new Resolution("person", List.of("p-boss"), null);
    access.answer(boss);

    DirectoryResolutions found = api.resolve("ws-1", MANAGER, "corr-1")
        .await().atMost(WAIT);

    assertEquals(List.of(boss), found.resolutions());
    assertEquals(List.of(new FakeAccess.Asked("ws-1", MANAGER, "corr-1")),
        access.asked());
  }

  @Test
  void letsTheFailureThroughToWhoTriesAgain() {
    access.goDown();
    UniAwait<DirectoryResolutions> fromTheDownAccess = api
        .resolve("ws-1", MANAGER, "corr-1").await();

    assertThrows(WebApplicationException.class,
        () -> fromTheDownAccess.atMost(WAIT));
  }

  @Test
  void writesTheRequestAndReadsTheAnswerOfTheContract()
      throws JsonProcessingException {
    DirectoryReferences both = new DirectoryReferences(
        List.of(MANAGER.references().get(0),
            new Reference("group", List.of("Compras", "g-2"), null)));

    assertEquals(json.readTree("""
        {"references":[
        {"kind":"position","values":["Gestor"],"sameUnitAs":"p-ana"},
        {"kind":"group","values":["Compras","g-2"]}]}"""),
        json.valueToTree(both));
    assertEquals(
        new DirectoryResolutions(
            List.of(new Resolution("group", List.of("g-1"),
                "unknown_reference"))),
        json.readValue("""
            {"resolutions":[{"kind":"group","ids":["g-1"],
            "gap":"unknown_reference","later":1}]}""",
            DirectoryResolutions.class));
  }
}
