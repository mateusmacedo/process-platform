package dev.processplatform.tracing;

import io.opentelemetry.api.common.Attributes;
import io.opentelemetry.api.common.AttributesBuilder;
import io.opentelemetry.api.trace.SpanContext;
import io.opentelemetry.api.trace.TraceFlags;
import io.opentelemetry.api.trace.TraceState;
import io.opentelemetry.api.trace.TraceStateBuilder;
import io.opentelemetry.api.trace.StatusCode;
import io.opentelemetry.sdk.common.InstrumentationScopeInfo;
import io.opentelemetry.sdk.common.InstrumentationScopeInfoBuilder;
import io.opentelemetry.sdk.resources.Resource;
import io.opentelemetry.sdk.trace.ReadableSpan;
import io.opentelemetry.sdk.trace.SdkTracerProvider;
import io.opentelemetry.sdk.trace.data.DelegatingSpanData;
import io.opentelemetry.sdk.trace.data.EventData;
import io.opentelemetry.sdk.trace.data.LinkData;
import io.opentelemetry.sdk.trace.data.SpanData;
import io.opentelemetry.sdk.trace.data.StatusData;
import io.vertx.core.json.JsonArray;
import io.vertx.core.json.JsonObject;
import java.util.ArrayList;
import java.util.List;

/**
 * O span descrito por um caso de conformidade.
 *
 * <p>
 * WHY: os totais declarados são maiores que os itens, como num span em que o
 * limite do SDK cortou algo; assim o teste vê se a limpeza os refaz.
 */
class CaseSpan extends DelegatingSpanData {

  private static final int CUT_BY_THE_SDK = 3;
  private static final String TRACE_ID = "0af7651916cd43dd8448eb211c80319c";

  private final JsonObject description;

  CaseSpan(JsonObject description) {
    super(emptySpan());
    this.description = description;
  }

  static CaseSpan named(String name) {
    return new CaseSpan(new JsonObject().put("name", name));
  }

  private static SpanData emptySpan() {
    try (SdkTracerProvider provider = SdkTracerProvider.builder().build()) {
      return ((ReadableSpan) provider.get("cases").spanBuilder("empty")
          .startSpan()).toSpanData();
    }
  }

  @Override
  public String getName() {
    return description.getString("name");
  }

  @Override
  public SpanContext getSpanContext() {
    return SpanContext.create(TRACE_ID, "00000000000000a1",
        TraceFlags.getSampled(), traceState("traceState", description));
  }

  @Override
  public SpanContext getParentSpanContext() {
    return SpanContext.createFromRemoteParent(TRACE_ID, "00000000000000a2",
        TraceFlags.getSampled(),
        traceState("parentTraceState", description));
  }

  @Override
  public StatusData getStatus() {
    JsonObject status = object(description, "status");
    return StatusData.create(
        StatusCode.valueOf(status.getString("code", "UNSET")),
        status.getString("description", ""));
  }

  @Override
  public Attributes getAttributes() {
    return attributes(description, "attributes");
  }

  @Override
  public List<EventData> getEvents() {
    List<EventData> events = new ArrayList<>();
    for (Object item : array(description, "events")) {
      JsonObject event = (JsonObject) item;
      Attributes content = attributes(event, "attributes");
      events.add(EventData.create(1, event.getString("name"), content,
          content.size() + CUT_BY_THE_SDK));
    }
    return events;
  }

  @Override
  public List<LinkData> getLinks() {
    List<LinkData> links = new ArrayList<>();
    for (Object item : array(description, "links")) {
      JsonObject link = (JsonObject) item;
      Attributes content = attributes(link, "attributes");
      SpanContext context = SpanContext.createFromRemoteParent(TRACE_ID,
          "00000000000000a3", TraceFlags.getSampled(),
          traceState("traceState", link));
      links.add(LinkData.create(context, content,
          content.size() + CUT_BY_THE_SDK));
    }
    return links;
  }

  @Override
  public Resource getResource() {
    return Resource.create(attributes(description, "resource"));
  }

  @Override
  public InstrumentationScopeInfo getInstrumentationScopeInfo() {
    JsonObject scope = object(description, "scope");
    InstrumentationScopeInfoBuilder builder = InstrumentationScopeInfo
        .builder(scope.getString("name", ""))
        .setAttributes(attributes(scope, "attributes"));
    if (scope.containsKey("version")) {
      builder.setVersion(scope.getString("version"));
    }
    return builder.build();
  }

  @Override
  public int getTotalAttributeCount() {
    return getAttributes().size() + CUT_BY_THE_SDK;
  }

  @Override
  public int getTotalRecordedEvents() {
    return getEvents().size() + CUT_BY_THE_SDK;
  }

  @Override
  public int getTotalRecordedLinks() {
    return getLinks().size() + CUT_BY_THE_SDK;
  }

  private static JsonObject object(JsonObject parent, String key) {
    return parent.getJsonObject(key, new JsonObject());
  }

  private static JsonArray array(JsonObject parent, String key) {
    return parent.getJsonArray(key, new JsonArray());
  }

  private static Attributes attributes(JsonObject parent, String key) {
    AttributesBuilder result = Attributes.builder();
    object(parent, key).forEach(entry -> {
      if (entry.getValue() instanceof Number number) {
        result.put(entry.getKey(), number.longValue());
      } else {
        result.put(entry.getKey(), (String) entry.getValue());
      }
    });
    return result.build();
  }

  private static TraceState traceState(String key, JsonObject parent) {
    TraceStateBuilder state = TraceState.builder();
    for (String member : parent.getString(key, "").split(",")) {
      int separator = member.indexOf('=');
      if (separator > 0) {
        state.put(member.substring(0, separator),
            member.substring(separator + 1));
      }
    }
    return state.build();
  }
}
