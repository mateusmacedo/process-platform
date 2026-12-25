package dev.processplatform.process.graph.domain.model;

import static dev.processplatform.process.graph.domain.model.TestActivities.EMAIL_SEND;
import static dev.processplatform.process.graph.domain.model.TestActivities.HTTP_REQUEST;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import dev.processplatform.process.graph.domain.port.out.ActivityTypes;

class ActivityTypeTest {

  @Test
  void readsTheActivityWrittenInTheBlockByNameAndVersion() {
    assertEquals(Optional.of(new ActivityRef("http.request", 1)),
        ActivityRef.parse("http.request.v1"));
    assertEquals(Optional.of(new ActivityRef("a.v1", 12)),
        ActivityRef.parse("a.v1.v12"));
    assertEquals("email.send.v3", new ActivityRef("email.send", 3).text());
  }

  @ParameterizedTest
  @NullSource
  @ValueSource(strings = {"", "http.request", "http.request.v0",
      "http.request.v", ".v1", "http request.v1", " http.request.v1",
      "http.request.v01", "http.request.v1234567890"})
  void aTextOutOfTheShapeIsNoActivity(String written) {
    assertEquals(Optional.empty(), ActivityRef.parse(written));
  }

  @Test
  void refusesAnActivityWithoutNameOrBeforeTheFirstVersion() {
    assertThrows(IllegalArgumentException.class,
        () -> new ActivityRef(" ", 1));
    assertThrows(IllegalArgumentException.class,
        () -> new ActivityRef("http.request", 0));
  }

  @Test
  void namesTheCategoriesAsTheCatalogWrites() {
    assertEquals(Optional.of(ActivityCategory.MESSAGE),
        ActivityCategory.fromValue("message"));
    assertEquals("request", ActivityCategory.REQUEST.value());
    assertEquals(Optional.empty(), ActivityCategory.fromValue("other"));
  }

  @Test
  void findsTheInputFieldsAndTellsTheMessageActivities() {
    assertEquals("Caminho", HTTP_REQUEST.inputField("path").orElseThrow()
        .title());
    assertEquals(Optional.empty(), HTTP_REQUEST.inputField("status"));
    assertFalse(HTTP_REQUEST.isMessage());
    assertTrue(EMAIL_SEND.isMessage());
  }

  @Test
  void theOutputBecomesTheResultFieldsReadByName() {
    assertEquals(List.of(
        new StepField("status", "Status da resposta", "number", true, null,
            "status", null),
        new StepField("body", "Corpo da resposta", "text", false, null,
            "body", null)),
        HTTP_REQUEST.resultFields());
  }

  @Test
  void eachFieldTypeIsReadAsTheStepFieldOfThePanel() {
    ActivityField choice = ActivityField.choice("kind", "", false,
        List.of("a", "b"));

    assertEquals(new StepField("kind", "kind", StepField.CHOICE, false,
        List.of("a", "b"), "kind", null), choice.asResultField());
    assertEquals("checkbox", ActivityField.of("ok", "Confere",
        ActivityField.Type.BOOLEAN, false).asResultField().type());
    assertEquals("date", ActivityField.Type.DATE.stepFieldType());
  }

  @Test
  void onlyTheClosedListHasValuesAndItNeedsSome() {
    List<String> none = List.of();
    List<String> values = List.of("a");

    assertThrows(IllegalArgumentException.class, () -> ActivityField
        .choice("kind", "Tipo", false, none));
    assertThrows(IllegalArgumentException.class,
        () -> new ActivityField("kind", "Tipo", ActivityField.Type.TEXT,
            false, values));
    assertThrows(IllegalArgumentException.class, () -> ActivityField.of(" ",
        "Tipo", ActivityField.Type.TEXT, false));
  }

  @Test
  void refusesAnActivityThatRepeatsAField() {
    ActivityRef ref = new ActivityRef("x", 1);
    ActivityField field = ActivityField.of("a", "A", ActivityField.Type.TEXT,
        false);
    List<ActivityField> repeated = List.of(field, field);
    List<ActivityField> single = List.of(field);

    assertThrows(IllegalArgumentException.class,
        () -> new ActivityType(ref, "X", ActivityCategory.REQUEST, "http",
            repeated, single));
    assertThrows(IllegalArgumentException.class,
        () -> new ActivityType(ref, "X", ActivityCategory.REQUEST, "http",
            single, repeated));
  }

  @Test
  void keepsTheFailureCodesWhenTheCatalogSaysThem() {
    assertEquals(List.of("order_not_found"),
        OperationGraphs.ORDER_LOOKUP.failureCodes());
    assertEquals(List.of(), HTTP_REQUEST.failureCodes());
  }

  @Test
  void theCatalogFindsEachVersionByItsReference() {
    ActivityTypes catalog = TestActivities.catalog();

    assertEquals(Optional.of(HTTP_REQUEST),
        catalog.find(new ActivityRef("http.request", 1)));
    assertEquals(Optional.empty(),
        catalog.find(new ActivityRef("http.request", 2)));
    assertEquals(Optional.empty(),
        ActivityTypes.none().find(HTTP_REQUEST.ref()));
  }

  @Test
  void refusesACatalogThatRepeatsAVersion() {
    List<ActivityType> repeated = List.of(HTTP_REQUEST, HTTP_REQUEST);

    assertThrows(IllegalArgumentException.class,
        () -> ActivityTypes.of(repeated));
  }
}
