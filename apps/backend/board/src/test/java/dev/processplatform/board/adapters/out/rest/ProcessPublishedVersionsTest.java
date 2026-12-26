package dev.processplatform.board.adapters.out.rest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.List;
import java.util.Set;

import org.eclipse.microprofile.jwt.JsonWebToken;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.domain.model.ProcessStart;
import dev.processplatform.board.core.domain.model.ProcessVersionRef;
import dev.processplatform.board.core.domain.model.PublishedVersion;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;
import jakarta.ws.rs.ProcessingException;
import jakarta.ws.rs.WebApplicationException;

class ProcessPublishedVersionsTest {

  private static final WorkspaceId LEGAL = new WorkspaceId("w-legal");
  private static final ProcessVersionRef CONTRACTS = new ProcessVersionRef(
      "proc-contratos", 5);
  private static final Duration PATIENCE = Duration.ofSeconds(5);
  private static final ObjectMapper JSON = new ObjectMapper();
  private static final String DOCUMENT = """
      {"version": 2, "graph": {"nodes": [
        {"id": "start", "type": "start", "data": {}},
        {"id": "review", "type": "task",
         "data": {"milestone": " Em análise "}},
        {"id": "approve", "type": "approval", "data": {"milestone": ""}},
        {"id": "sub", "type": "subprocess", "data": {"process": {
          "nodes": [{"id": "pay", "type": "task",
                     "data": {"milestone": "Pago"}}],
          "edges": []}}},
        {"id": "call", "type": "subprocess",
         "data": {"called": {"processId": "outro", "version": 1}}}
      ], "edges": []}}
      """;

  private final ProcessClient process = mock(ProcessClient.class);
  private final JsonWebToken token = mock(JsonWebToken.class);
  private final ProcessPublishedVersions versions = new ProcessPublishedVersions(
      process, token);

  @BeforeEach
  void signIn() {
    when(token.getRawToken()).thenReturn("token-ana");
  }

  private void answer(Uni<ProcessClient.Version> response) {
    when(process.version(anyString(), anyString(), anyString(), anyInt()))
        .thenReturn(response);
  }

  private static PublishedVersion await(Uni<PublishedVersion> pending) {
    return pending.await().atMost(PATIENCE);
  }

  private static JsonNode document(String json) {
    try {
      return JSON.readTree(json);
    } catch (JsonProcessingException malformed) {
      throw new IllegalArgumentException(malformed);
    }
  }

  @Test
  void describesTheVersionWithTheMilestonesOfTheDrawingAndItsInnerCanvases() {
    answer(Uni.createFrom()
        .item(new ProcessClient.Version(5, true, document(DOCUMENT))));

    PublishedVersion found = await(versions.find(LEGAL, CONTRACTS));

    assertEquals(new PublishedVersion(CONTRACTS, true,
        Set.of("Em análise", "Pago"),
        List.of(ProcessStart.plain("start", ""))), found);
    verify(process).version("Bearer token-ana", "w-legal", "proc-contratos",
        5);
  }

  @Test
  void describesADeactivatedVersionWithoutDrawing() {
    answer(Uni.createFrom().item(new ProcessClient.Version(5, false, null)));

    assertEquals(new PublishedVersion(CONTRACTS, false, Set.of(), List.of()),
        await(versions.find(LEGAL, CONTRACTS)));
  }

  @Test
  void answersNothingWhenTheVersionIsNotPublished() {
    answer(Uni.createFrom().failure(new WebApplicationException(404)));

    assertNull(await(versions.find(LEGAL, CONTRACTS)));
  }

  @Test
  void refusesThePersonWhoCannotReadTheProcess() {
    answer(Uni.createFrom().failure(new WebApplicationException(403)));
    Uni<PublishedVersion> lookup = versions.find(LEGAL, CONTRACTS);

    BoardError error = assertThrows(BoardError.class, () -> await(lookup));

    assertEquals(BoardError.Code.FORBIDDEN, error.code());
  }

  @Test
  void turnsAnyOtherFailureIntoAnUnavailableProcess() {
    answer(Uni.createFrom().failure(new WebApplicationException(401)));
    Uni<PublishedVersion> rejected = versions.find(LEGAL, CONTRACTS);
    BoardError fromStatus = assertThrows(BoardError.class,
        () -> await(rejected));
    answer(Uni.createFrom().failure(new ProcessingException("timeout")));
    Uni<PublishedVersion> timedOut = versions.find(LEGAL, CONTRACTS);

    BoardError fromTimeout = assertThrows(BoardError.class,
        () -> await(timedOut));

    assertEquals(BoardError.Code.PROCESS_UNAVAILABLE, fromStatus.code());
    assertEquals(BoardError.Code.PROCESS_UNAVAILABLE, fromTimeout.code());
  }
}
