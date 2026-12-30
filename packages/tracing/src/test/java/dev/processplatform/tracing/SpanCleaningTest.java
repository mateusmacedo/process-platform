package dev.processplatform.tracing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.opentelemetry.api.common.Attributes;
import io.opentelemetry.api.trace.SpanContext;
import io.opentelemetry.sdk.trace.data.EventData;
import io.opentelemetry.sdk.trace.data.LinkData;
import io.opentelemetry.sdk.trace.data.SpanData;
import io.vertx.core.json.JsonObject;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.api.Test;

class SpanCleaningTest {

  private static final String CASES = "/conformance/span-cleaning-cases.json";
  private static final Path LIST = Path
      .of("../contracts/telemetry/span-attributes.json");

  static Stream<Arguments> cases() {
    return new JsonObject(resource(CASES)).getJsonArray("cases").stream()
        .map(JsonObject.class::cast)
        .map(item -> Arguments.of(item.getString("name"),
            item.getJsonObject("span"), item.getJsonObject("expected")));
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("cases")
  void followsTheConformanceCase(String name, JsonObject span,
      JsonObject expected) {
    SpanData cleaned = SpanCleaning.clean(new CaseSpan(span));

    assertEquals(View.of(new CaseSpan(expected)), View.of(cleaned));
    assertNothingDropped(cleaned);
  }

  @Test
  void keepsExactlyTheAttributesOfTheSourceList() {
    List<String> keys = sourceList();
    JsonObject attributes = new JsonObject().put("outside.the.list", "x");
    keys.forEach(key -> attributes.put(key, "valor"));

    SpanData cleaned = SpanCleaning.clean(new CaseSpan(
        new JsonObject().put("name", "executar").put("attributes",
            attributes)));

    assertEquals(keys.size(), SpanCleaning.attributes());
    assertEquals(keys.size(), cleaned.getAttributes().size());
    keys.forEach(key -> assertTrue(cleaned.getAttributes().asMap().keySet()
        .stream().anyMatch(kept -> kept.getKey().equals(key)), key));
  }

  @Test
  void keepsWhetherEachContextCameFromOutside() {
    SpanData cleaned = SpanCleaning.clean(CaseSpan.named("executar"));

    assertFalse(cleaned.getSpanContext().isRemote());
    assertTrue(cleaned.getParentSpanContext().isRemote());
    assertTrue(cleaned.getSpanContext().isSampled());
  }

  @Test
  void isEqualToAnotherCleaningOfTheSameSpan() {
    CaseSpan original = CaseSpan.named("GET /pessoas?token=abc");

    SpanData first = SpanCleaning.clean(original);
    SpanData second = SpanCleaning.clean(original);

    assertEquals(first, second);
    assertEquals(first.hashCode(), second.hashCode());
  }

  private static void assertNothingDropped(SpanData span) {
    assertEquals(span.getAttributes().size(), span.getTotalAttributeCount());
    assertEquals(span.getEvents().size(), span.getTotalRecordedEvents());
    assertEquals(span.getLinks().size(), span.getTotalRecordedLinks());
    for (EventData event : span.getEvents()) {
      assertEquals(event.getAttributes().size(),
          event.getTotalAttributeCount());
    }
    for (LinkData link : span.getLinks()) {
      assertEquals(link.getAttributes().size(), link.getTotalAttributeCount());
    }
  }

  private static List<String> sourceList() {
    try {
      return new JsonObject(Files.readString(LIST)).getJsonArray("attributes")
          .stream().map(String.class::cast).toList();
    } catch (IOException cause) {
      throw new UncheckedIOException(cause);
    }
  }

  private static String resource(String name) {
    try (InputStream content = SpanCleaningTest.class
        .getResourceAsStream(name)) {
      return new String(content.readAllBytes(), StandardCharsets.UTF_8);
    } catch (IOException cause) {
      throw new UncheckedIOException(cause);
    }
  }

  private record View(String name, String status, Map<String, String> state,
      Map<String, String> parentState, Attributes attributes,
      List<String> events, List<String> links, Attributes resource,
      String scope) {

    static View of(SpanData span) {
      return new View(span.getName(),
          span.getStatus().getStatusCode() + " "
              + span.getStatus().getDescription(),
          state(span.getSpanContext()), state(span.getParentSpanContext()),
          span.getAttributes(),
          span.getEvents().stream()
              .map(event -> event.getName() + " " + event.getAttributes())
              .toList(),
          span.getLinks().stream()
              .map(link -> state(link.getSpanContext()) + " "
                  + link.getAttributes())
              .toList(),
          span.getResource().getAttributes(),
          span.getInstrumentationScopeInfo().getName() + " "
              + span.getInstrumentationScopeInfo().getVersion() + " "
              + span.getInstrumentationScopeInfo().getAttributes());
    }

    private static Map<String, String> state(SpanContext context) {
      return context.getTraceState().asMap();
    }
  }
}
