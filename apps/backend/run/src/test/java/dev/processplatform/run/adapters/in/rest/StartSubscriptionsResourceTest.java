package dev.processplatform.run.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasKey;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.StartSchedule;
import dev.processplatform.run.adapters.out.persistence.InMemoryStartSubscriptions;
import dev.processplatform.run.core.domain.model.LastStart;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.StartRefusal;
import dev.processplatform.run.core.domain.model.StartSamples;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;
import jakarta.inject.Inject;

/** O que a tela do vínculo por evento lê dos Inícios inscritos. */
@QuarkusTest
@TestSecurity(user = "sub-ana")
@OidcSecurity(claims = {@Claim(key = "iss", value = "https://issuer.test/pool"),
    @Claim(key = "sub", value = "sub-ana")})
class StartSubscriptionsResourceTest extends ResourceTestBase {

  private static final String STARTS = "/v1/workspaces/w-1/boards/b-1"
      + "/start-subscriptions";
  private static final Instant ONE_PM = StartSamples.ACTIVATED
      .plus(Duration.ofHours(1));

  @Inject
  InMemoryStartSubscriptions subscriptions;

  @BeforeEach
  void startWithoutSubscriptions() {
    subscriptions.clear();
  }

  private void occurred(String node, Optional<RunId> run,
      Optional<StartRefusal> refusal, Optional<LastStart.Count> count) {
    subscriptions.occurred(WORKSPACE, new LastStart(StartSamples.BOARD,
        StartSamples.BINDING.key(), node, ONE_PM, run, refusal, count)).await()
        .indefinitely();
  }

  @Test
  void theBoardWithoutABindingByEventHasNoStarts() {
    given().when().get(STARTS).then().statusCode(200).body("items", empty());
  }

  @Test
  void theTimerTellsItsScheduleTheNextFiringAndTheLastOccurrence() {
    subscriptions.put(StartSamples.binding(StartSamples.timed("t",
        new StartSchedule(null, "R/PT1H", "America/Sao_Paulo"))));
    occurred("t", Optional.of(new RunId("r-1")), Optional.empty(),
        Optional.of(new LastStart.Count(StartSamples.ACTIVATED, 1)));

    given().when().get(STARTS).then().statusCode(200)
        .body("items[0].bindingKey", is("k-buy"))
        .body("items[0].bindingVersion", is(3))
        .body("items[0].processId", is("p-buy"))
        .body("items[0].processVersion", is(2))
        .body("items[0].processName", is("Compras"))
        .body("items[0].activatedAt", is("2026-12-10T12:00:00Z"))
        .body("items[0].starts[0].nodeId", is("t"))
        .body("items[0].starts[0].name", is("Início t"))
        .body("items[0].starts[0].kind", is("timer"))
        .body("items[0].starts[0].timeCycle", is("R/PT1H"))
        .body("items[0].starts[0].timeZone", is("America/Sao_Paulo"))
        .body("items[0].starts[0].nextAt", is("2026-12-10T14:00:00Z"))
        .body("items[0].starts[0].lastOccurrence.occurredAt",
            is("2026-12-10T13:00:00Z"))
        .body("items[0].starts[0].lastOccurrence.runId", is("r-1"))
        .body("items[0].starts[0].lastOccurrence", not(hasKey("refusal")));
  }

  @Test
  void theSignalAndTheMessageTellTheNameOfTheEvent() {
    subscriptions.put(
        StartSamples.binding(StartSamples.bySignal("s", "estoque.baixo"),
            StartSamples.byMessage("m", "pedido.recebido")));

    given().when().get(STARTS).then().statusCode(200)
        .body("items[0].starts.kind", contains("signal", "message"))
        .body("items[0].starts.eventName",
            contains("estoque.baixo", "pedido.recebido"))
        .body("items[0].starts[0].nextAt", nullValue())
        .body("items[0].starts[0].timeCycle", nullValue())
        .body("items[0].starts[0].lastOccurrence", nullValue());
  }

  @Test
  void theRefusedOccurrenceTellsTheReasonAndNoRun() {
    subscriptions.put(StartSamples
        .binding(StartSamples.bySignal("s", "estoque.baixo")));
    occurred("s", Optional.empty(), Optional.of(StartRefusal.VERSION_INACTIVE),
        Optional.empty());

    given().when().get(STARTS).then().statusCode(200)
        .body("items[0].starts[0].lastOccurrence.refusal",
            is("version-inactive"))
        .body("items[0].starts[0].lastOccurrence.runId", nullValue());
  }

  @Test
  void theDateAlreadyFiredAndTheBrokenTimerHaveNoNextFiring() {
    subscriptions.put(StartSamples.binding(
        StartSamples.byDate("d", "2026-12-10T13:00:00Z"),
        StartSamples.broken("x", "O fuso horário não existe.")));
    occurred("d", Optional.of(new RunId("r-1")), Optional.empty(),
        Optional.of(new LastStart.Count(StartSamples.ACTIVATED, 1)));

    given().when().get(STARTS).then().statusCode(200)
        .body("items[0].starts[0].timeDate", is("2026-12-10T13:00:00Z"))
        .body("items[0].starts[0].nextAt", nullValue())
        .body("items[0].starts[1].problem", is("O fuso horário não existe."))
        .body("items[0].starts[1].nextAt", nullValue());
  }

  @Test
  void theOtherBoardAndTheOneWhoCannotReadGetNothing() {
    subscriptions.put(StartSamples
        .binding(StartSamples.bySignal("s", "estoque.baixo")));

    given().when()
        .get("/v1/workspaces/w-1/boards/b-2/start-subscriptions").then()
        .statusCode(200).body("items", empty());
    grant(List.of("tasks:read"));
    given().when().get(STARTS).then().statusCode(403);
  }
}
