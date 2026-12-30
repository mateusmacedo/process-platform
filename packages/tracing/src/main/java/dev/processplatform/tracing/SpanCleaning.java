package dev.processplatform.tracing;

import io.opentelemetry.api.common.AttributeKey;
import io.opentelemetry.api.common.Attributes;
import io.opentelemetry.api.common.AttributesBuilder;
import io.opentelemetry.api.trace.SpanContext;
import io.opentelemetry.api.trace.TraceState;
import io.opentelemetry.sdk.common.InstrumentationScopeInfo;
import io.opentelemetry.sdk.resources.Resource;
import io.opentelemetry.sdk.trace.data.DelegatingSpanData;
import io.opentelemetry.sdk.trace.data.EventData;
import io.opentelemetry.sdk.trace.data.LinkData;
import io.opentelemetry.sdk.trace.data.SpanData;
import io.opentelemetry.sdk.trace.data.StatusData;
import io.vertx.core.json.JsonObject;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Limpa o span na origem: dele não sai endereço, query, identificador nem texto
 * livre. A lista de atributos vem de
 * {@code packages/contracts/telemetry/span-attributes.json}.
 *
 * <p>
 * NOTE: mesmas regras e mesma ordem do {@code transform/scrub} do Collector.
 */
public final class SpanCleaning {

  private static final String LIST = "span-attributes.json";

  private static final AttributeKey<String> REQUEST_METHOD = AttributeKey
      .stringKey("http.request.method");
  private static final AttributeKey<String> LEGACY_METHOD = AttributeKey
      .stringKey("http.method");
  private static final AttributeKey<String> ROUTE = AttributeKey
      .stringKey("http.route");
  private static final AttributeKey<String> RPC_METHOD = AttributeKey
      .stringKey("rpc.method");

  private static final String EXCEPTION_TYPE = "exception.type";
  private static final String EXCEPTION_EVENT = "exception";
  private static final String OTHER_EVENT = "event";

  private static final Pattern QUERY = Pattern.compile("\\?.*", Pattern.DOTALL);
  private static final Pattern UUID = Pattern.compile(
      "[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}");
  private static final Pattern NUMBER = Pattern.compile("/\\d+");

  // WHY: lista ilegível derruba a aplicação na partida, antes de qualquer span.
  private static final Set<String> ALLOWED = readList();

  private SpanCleaning() {
  }

  /** Número de chaves que um span pode levar. */
  public static int attributes() {
    return ALLOWED.size();
  }

  /** Copia o span só com o que pode sair do serviço. */
  public static SpanData clean(SpanData span) {
    return new CleanedSpanData(span);
  }

  private static Set<String> readList() {
    try (InputStream content = SpanCleaning.class.getResourceAsStream(LIST)) {
      if (content == null) {
        throw new IllegalStateException("lista de atributos ausente: " + LIST);
      }
      String json = new String(content.readAllBytes(), StandardCharsets.UTF_8);
      Set<String> keys = new JsonObject(json).getJsonArray("attributes")
          .stream().map(String.class::cast)
          .collect(Collectors.toUnmodifiableSet());
      if (keys.isEmpty()) {
        throw new IllegalStateException("lista de atributos vazia: " + LIST);
      }
      return keys;
    } catch (IOException cause) {
      throw new UncheckedIOException(cause);
    }
  }

  private static Attributes allowed(Attributes attributes) {
    AttributesBuilder kept = attributes.toBuilder();
    kept.removeIf(key -> !ALLOWED.contains(key.getKey()));
    return kept.build();
  }

  // WHY: o evento é recriado sem a exceção de origem, que levaria a mensagem e a
  // pilha.
  private static EventData cleanedEvent(EventData event) {
    boolean exception = EXCEPTION_EVENT.equals(event.getName());
    Attributes kept = allowed(event.getAttributes());
    if (exception) {
      AttributesBuilder type = kept.toBuilder();
      type.removeIf(key -> !EXCEPTION_TYPE.equals(key.getKey()));
      kept = type.build();
    }
    return EventData.create(event.getEpochNanos(),
        exception ? EXCEPTION_EVENT : OTHER_EVENT, kept, kept.size());
  }

  private static LinkData cleanedLink(LinkData link) {
    Attributes kept = allowed(link.getAttributes());
    return LinkData.create(withoutTraceState(link.getSpanContext()), kept,
        kept.size());
  }

  private static SpanContext withoutTraceState(SpanContext context) {
    if (context.isRemote()) {
      return SpanContext.createFromRemoteParent(context.getTraceId(),
          context.getSpanId(), context.getTraceFlags(),
          TraceState.getDefault());
    }
    return SpanContext.create(context.getTraceId(), context.getSpanId(),
        context.getTraceFlags(), TraceState.getDefault());
  }

  // WHY: os três totais acompanham o que sobrou; com os do original, o envio
  // marcaria cada span como tendo dados descartados pelo limite do SDK.
  private static final class CleanedSpanData extends DelegatingSpanData {

    private final String name;
    private final SpanContext context;
    private final SpanContext parent;
    private final Attributes keptAttributes;
    private final List<EventData> events;
    private final List<LinkData> links;
    private final StatusData status;
    private final Resource resource;
    private final InstrumentationScopeInfo scope;

    CleanedSpanData(SpanData span) {
      super(span);
      name = cleanedName(span);
      context = withoutTraceState(span.getSpanContext());
      parent = withoutTraceState(span.getParentSpanContext());
      keptAttributes = allowed(span.getAttributes());
      events = span.getEvents().stream().map(SpanCleaning::cleanedEvent)
          .toList();
      links = span.getLinks().stream().map(SpanCleaning::cleanedLink).toList();
      status = StatusData.create(span.getStatus().getStatusCode(), "");
      resource = cleanedResource(span.getResource());
      scope = cleanedScope(span.getInstrumentationScopeInfo());
    }

    @Override
    public String getName() {
      return name;
    }

    @Override
    public SpanContext getSpanContext() {
      return context;
    }

    @Override
    public SpanContext getParentSpanContext() {
      return parent;
    }

    @Override
    public Attributes getAttributes() {
      return keptAttributes;
    }

    @Override
    public List<EventData> getEvents() {
      return events;
    }

    @Override
    public List<LinkData> getLinks() {
      return links;
    }

    @Override
    public StatusData getStatus() {
      return status;
    }

    @Override
    public Resource getResource() {
      return resource;
    }

    @Override
    public InstrumentationScopeInfo getInstrumentationScopeInfo() {
      return scope;
    }

    @Override
    public int getTotalAttributeCount() {
      return keptAttributes.size();
    }

    @Override
    public int getTotalRecordedEvents() {
      return events.size();
    }

    @Override
    public int getTotalRecordedLinks() {
      return links.size();
    }

    private static String cleanedName(SpanData span) {
      String cleaned = httpName(span.getName(), span.getAttributes());
      cleaned = QUERY.matcher(cleaned).replaceAll("");
      cleaned = UUID.matcher(cleaned).replaceAll("{id}");
      return NUMBER.matcher(cleaned).replaceAll("/{id}");
    }

    // WHY: o span do SDK da AWS leva atributos HTTP, mas o nome dele é o da
    // operação, sem dado; o rpc.method o identifica, e o nome fica.
    private static String httpName(String spanName,
        Attributes attributes) {
      String result = spanName;
      String route = attributes.get(ROUTE);
      String method = attributes.get(REQUEST_METHOD);
      if (method != null && route != null) {
        result = method + " " + route;
      } else if (method != null && attributes.get(RPC_METHOD) == null) {
        result = method;
      }
      String legacy = attributes.get(LEGACY_METHOD);
      if (legacy != null) {
        result = route == null ? legacy : legacy + " " + route;
      }
      return result;
    }

    private static Resource cleanedResource(Resource original) {
      return Resource.create(allowed(original.getAttributes()),
          original.getSchemaUrl());
    }

    private static InstrumentationScopeInfo cleanedScope(
        InstrumentationScopeInfo original) {
      return InstrumentationScopeInfo.builder(original.getName())
          .setVersion(original.getVersion())
          .setSchemaUrl(original.getSchemaUrl())
          .setAttributes(allowed(original.getAttributes())).build();
    }

    // WHY: a igualdade do DelegatingSpanData já compara pelos getters, que
    // devolvem os valores limpos.
    @Override
    public boolean equals(Object other) {
      return super.equals(other);
    }

    @Override
    public int hashCode() {
      return super.hashCode();
    }
  }
}
