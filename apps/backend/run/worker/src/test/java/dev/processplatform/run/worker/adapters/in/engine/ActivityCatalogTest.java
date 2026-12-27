package dev.processplatform.run.worker.adapters.in.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.ActivityRef;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.TestActivities;
import dev.processplatform.process.graph.domain.model.TestGraphs;

/**
 * O catálogo de atividades que o build copia de {@code packages/contracts}
 * (ADR 0044): as entradas como a lib as descreve e a política de cada uma.
 */
class ActivityCatalogTest {

  private static final ActivityRef HTTP = new ActivityRef("http.request", 1);
  private static final ActivityRef HTTP_OPERATION = new ActivityRef(
      "http.operation", 1);
  private static final ActivityRef SOAP_CALL = new ActivityRef("soap.call",
      1);

  @Test
  void readsTheEntriesOfTheContractsAsTheLibraryDescribesThem() {
    assertEquals(
        Set.of("http.request.v1", "http.operation.v1", "soap.call.v1",
            "email.send.v1"),
        ActivityCatalog.BUILT_IN.names());
    assertEquals(Optional.of(TestActivities.HTTP_REQUEST),
        ActivityCatalog.BUILT_IN.find(HTTP));
    assertEquals(Optional.of(TestActivities.EMAIL_SEND),
        ActivityCatalog.BUILT_IN.find(new ActivityRef("email.send", 1)));
    assertEquals(Optional.empty(),
        ActivityCatalog.BUILT_IN.find(new ActivityRef("http.request", 9)));
  }

  @Test
  void onlyTheEntryWithTheContractIsGuidedByTheOperation() {
    assertTrue(ActivityCatalog.BUILT_IN.find(HTTP_OPERATION).orElseThrow()
        .guidedByOperation());
    assertTrue(ActivityCatalog.BUILT_IN.find(SOAP_CALL).orElseThrow()
        .guidedByOperation());
    assertFalse(ActivityCatalog.BUILT_IN.find(HTTP).orElseThrow()
        .guidedByOperation());
  }

  @Test
  void refusesAContractItDoesNotKnow() {
    IllegalStateException unknown = assertThrows(IllegalStateException.class,
        () -> new ActivityCatalog("/activity-catalogs/unknown-contract/"));

    assertTrue(unknown.getMessage().contains("notice.send"),
        unknown.getMessage());
  }

  @Test
  void readsThePolicyOfEachActivity() {
    assertEquals(Optional.of(new ActivityCatalog.Policy(
        Duration.ofSeconds(30), Duration.ofSeconds(10), Duration.ofSeconds(1),
        2.0, Duration.ofSeconds(60), 5)),
        ActivityCatalog.BUILT_IN.policyOf(HTTP));
    assertEquals(Optional.empty(),
        ActivityCatalog.BUILT_IN.policyOf(new ActivityRef("ftp.put", 1)));
  }

  @Test
  void theTitleIsTheOneOfTheCatalogOrTheWrittenActivity() {
    assertEquals("Requisição HTTP",
        ActivityCatalog.titleOf(TestActivities.request("r")));
    assertEquals("ftp.put.v1",
        ActivityCatalog.titleOf(TestActivities.request("r")
            .with(NodeField.ACTIVITY_TYPE, "ftp.put.v1")));
    assertEquals("t", ActivityCatalog
        .titleOf(TestGraphs.node("t", NodeKind.AUTOMATED_TASK)));
  }

  @Test
  void refusesAFieldOutOfTheSubsetAfterReadingDatesAndTrueOrFalse() {
    IllegalStateException unsupported = assertThrows(
        IllegalStateException.class,
        () -> new ActivityCatalog("/activity-catalogs/unsupported/"));

    assertTrue(unsupported.getMessage().contains("array"),
        unsupported.getMessage());
  }

  @Test
  void refusesAnEntryNamedAfterAnotherVersionAndAMissingIndex() {
    IllegalStateException misnamed = assertThrows(
        IllegalStateException.class,
        () -> new ActivityCatalog("/activity-catalogs/misnamed/"));
    IllegalStateException missing = assertThrows(IllegalStateException.class,
        () -> new ActivityCatalog("/activity-catalogs/nowhere/"));

    assertTrue(misnamed.getMessage().contains("notice.send.v1.json"),
        misnamed.getMessage());
    assertTrue(missing.getMessage().contains("index.txt"),
        missing.getMessage());
  }
}
