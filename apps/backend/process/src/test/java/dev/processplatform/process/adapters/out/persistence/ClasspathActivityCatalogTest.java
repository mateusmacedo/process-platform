package dev.processplatform.process.adapters.out.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.UncheckedIOException;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.core.domain.model.ActivityCategory;
import dev.processplatform.process.core.domain.model.ActivityType;
import dev.processplatform.process.core.domain.model.ConnectionType;
import dev.processplatform.process.graph.domain.model.ActivityField;
import dev.processplatform.process.graph.domain.model.ActivityRef;

class ClasspathActivityCatalogTest {

  @Test
  void readsTheCatalogThatTheBuildCopiesFromTheContracts() {
    List<ActivityType> entries = new ClasspathActivityCatalog().all();

    assertEquals(
        List.of("email.send.v1", "http.operation.v1", "http.request.v1",
            "soap.call.v1"),
        entries.stream().map(ActivityType::key).toList());
    ActivityType request = entries.get(2);
    assertEquals(ActivityCategory.REQUEST, request.category());
    assertEquals(ConnectionType.HTTP, request.connectionType());
    assertEquals(30, request.timeoutSeconds());
    assertEquals(10, request.heartbeatSeconds());
    assertEquals(5, request.retry().maximumAttempts());
    assertEquals(List.of("method", "path"), request.input().get("required"));
    ActivityType email = entries.get(0);
    assertEquals(ActivityCategory.MESSAGE, email.category());
    assertEquals(ConnectionType.EMAIL, email.connectionType());
  }

  @Test
  void keepsEachVersionOfAnActivityAsItsOwnEntryInVersionOrder() {
    List<ActivityType> entries = new ClasspathActivityCatalog(
        "/activity-catalog/").all();

    assertEquals(List.of("sample.do.v1", "sample.do.v2"),
        entries.stream().map(ActivityType::key).toList());
    assertFalse(entries.get(0).safeToRepeat());
    assertTrue(entries.get(1).safeToRepeat());
    assertEquals(2.0, entries.get(1).retry().backoffCoefficient());
    Object properties = entries.get(0).output().get("properties");
    assertEquals(Map.of("done", Map.of("type", "boolean", "title", "Feito")),
        properties);
  }

  @Test
  void readsEachEntryAsTheFieldsThatTheValidationAndTheSimulationUse() {
    dev.processplatform.process.graph.domain.model.ActivityType request = new ClasspathActivityCatalog()
        .find(new ActivityRef("http.request", 1)).orElseThrow();

    assertEquals("Requisição HTTP", request.title());
    assertEquals(
        dev.processplatform.process.graph.domain.model.ActivityCategory.REQUEST,
        request.category());
    assertEquals("http", request.connectionType());
    assertEquals(List.of(
        ActivityField.choice("method", "Método", true,
            List.of("GET", "POST", "PUT", "PATCH", "DELETE")),
        ActivityField.of("path", "Caminho", ActivityField.Type.TEXT, true),
        ActivityField.of("body", "Corpo", ActivityField.Type.TEXT, false),
        ActivityField.choice("contentType", "Tipo do corpo", false,
            List.of("application/json", "text/plain"))),
        request.input());
    assertEquals(List.of(
        ActivityField.of("status", "Status da resposta",
            ActivityField.Type.NUMBER, true),
        ActivityField.of("body", "Corpo da resposta",
            ActivityField.Type.TEXT, false)),
        request.output());
  }

  @Test
  void readsWhichActivityTakesItsFieldsFromTheOperationOfTheBlock() {
    ClasspathActivityCatalog catalog = new ClasspathActivityCatalog();
    dev.processplatform.process.graph.domain.model.ActivityType guided = catalog
        .find(new ActivityRef("http.operation", 1)).orElseThrow();

    assertEquals(List.of(false, true, false, true), catalog.all().stream()
        .map(ActivityType::guidedByOperation).toList());
    assertTrue(guided.guidedByOperation());
    assertEquals("http", guided.connectionType());
    assertEquals(List.of(), guided.input());
    assertEquals(List.of(), guided.output());
    assertTrue(guided.failureCodes().containsAll(
        List.of("response_invalid", "response_too_large",
            "operation_invalid")));
    assertFalse(catalog.find(new ActivityRef("http.request", 1)).orElseThrow()
        .guidedByOperation());
  }

  @Test
  void refusesAnEntryWithAnUnknownContract() {
    IllegalStateException refused = assertThrows(IllegalStateException.class,
        () -> new ClasspathActivityCatalog(
            "/activity-catalog-unknown-contract/"));

    assertTrue(refused.getMessage().contains("contract"));
  }

  @Test
  void readsTheFailureCodesOfEachActivity() {
    ClasspathActivityCatalog catalog = new ClasspathActivityCatalog(
        "/activity-catalog/");

    assertEquals(List.of("sample_failed"),
        catalog.all().get(0).failureCodes());
    assertEquals(List.of("sample_failed"),
        catalog.find(new ActivityRef("sample.do", 1)).orElseThrow()
            .failureCodes());
  }

  @Test
  void readsTheDateTheNumberAndTheCheckboxOfTheCut() {
    dev.processplatform.process.graph.domain.model.ActivityType plan = new ClasspathActivityCatalog(
        "/activity-catalog-dated/")
        .find(new ActivityRef("sample.plan", 1)).orElseThrow();

    assertTrue(plan.isMessage());
    assertEquals("email", plan.connectionType());
    assertEquals(List.of(
        ActivityField.of("when", "Quando", ActivityField.Type.DATE, true),
        ActivityField.of("amount", "Valor", ActivityField.Type.NUMBER,
            false)),
        plan.input());
    assertEquals(List.of(ActivityField.of("done", "Feito",
        ActivityField.Type.BOOLEAN, false)), plan.output());
  }

  @Test
  void findsNoVersionOutsideTheCatalog() {
    ClasspathActivityCatalog catalog = new ClasspathActivityCatalog();

    assertEquals(Optional.empty(),
        catalog.find(new ActivityRef("http.request", 9)));
    assertEquals(Optional.empty(),
        catalog.find(new ActivityRef("sms.send", 1)));
  }

  @Test
  void refusesAFieldOutsideTheCutOfTheCatalog() {
    IllegalStateException refused = assertThrows(IllegalStateException.class,
        () -> new ClasspathActivityCatalog("/activity-catalog-out-of-cut/"));

    assertTrue(refused.getMessage().contains("amount"));
    assertTrue(refused.getMessage().contains("array"));
  }

  @Test
  void refusesAnEntryWhoseNameAndVersionDifferFromTheFile() {
    IllegalStateException refused = assertThrows(IllegalStateException.class,
        () -> new ClasspathActivityCatalog("/activity-catalog-misnamed/"));

    assertTrue(refused.getMessage().contains("sample.do.v2"));
  }

  @Test
  void refusesAnEntryWithAnUnknownCategory() {
    IllegalStateException refused = assertThrows(IllegalStateException.class,
        () -> new ClasspathActivityCatalog("/activity-catalog-unknown/"));

    assertTrue(refused.getMessage().contains("category"));
  }

  @Test
  void refusesAnEntryThatIsNotJson() {
    assertThrows(UncheckedIOException.class,
        () -> new ClasspathActivityCatalog("/activity-catalog-broken/"));
  }

  @Test
  void refusesACatalogWithoutTheIndex() {
    assertThrows(IllegalStateException.class,
        () -> new ClasspathActivityCatalog("/no-catalog/"));
  }
}
