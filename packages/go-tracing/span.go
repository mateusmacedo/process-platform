package gotracing

import (
	"regexp"

	"go.opentelemetry.io/otel/attribute"
	"go.opentelemetry.io/otel/sdk/instrumentation"
	"go.opentelemetry.io/otel/sdk/resource"
	sdktrace "go.opentelemetry.io/otel/sdk/trace"
	"go.opentelemetry.io/otel/trace"
)

const (
	requestMethodKey attribute.Key = "http.request.method"
	legacyMethodKey  attribute.Key = "http.method"
	routeKey         attribute.Key = "http.route"
	rpcMethodKey     attribute.Key = "rpc.method"
	exceptionTypeKey attribute.Key = "exception.type"

	exceptionEvent = "exception"
	otherEvent     = "event"
	idPlaceholder  = "{id}"
)

var (
	queryPattern  = regexp.MustCompile(`(?s)\?.*$`)
	uuidPattern   = regexp.MustCompile(`[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}`)
	numberPattern = regexp.MustCompile(`/[0-9]+`)
)

// WHY: tudo é calculado na criação, sob o recover de quem chama; o exportador
// só lê campos prontos. A interface embutida cobre o que não leva texto.
type cleanedSpan struct {
	sdktrace.ReadOnlySpan
	name        string
	spanContext trace.SpanContext
	parent      trace.SpanContext
	attributes  []attribute.KeyValue
	events      []sdktrace.Event
	links       []sdktrace.Link
	status      sdktrace.Status
	resource    *resource.Resource
	scope       instrumentation.Scope
}

func clean(span sdktrace.ReadOnlySpan) sdktrace.ReadOnlySpan {
	return &cleanedSpan{
		ReadOnlySpan: span,
		name:         cleanedName(span.Name(), span.Attributes()),
		spanContext:  withoutTraceState(span.SpanContext()),
		parent:       withoutTraceState(span.Parent()),
		attributes:   allowed(span.Attributes()),
		events:       cleanedEvents(span.Events()),
		links:        cleanedLinks(span.Links()),
		status:       sdktrace.Status{Code: span.Status().Code},
		resource:     cleanedResource(span.Resource()),
		scope:        cleanedScope(span.InstrumentationScope()),
	}
}

func (s *cleanedSpan) Name() string                     { return s.name }
func (s *cleanedSpan) SpanContext() trace.SpanContext   { return s.spanContext }
func (s *cleanedSpan) Parent() trace.SpanContext        { return s.parent }
func (s *cleanedSpan) Attributes() []attribute.KeyValue { return s.attributes }
func (s *cleanedSpan) Events() []sdktrace.Event         { return s.events }
func (s *cleanedSpan) Links() []sdktrace.Link           { return s.links }
func (s *cleanedSpan) Status() sdktrace.Status          { return s.status }
func (s *cleanedSpan) Resource() *resource.Resource     { return s.resource }

func (s *cleanedSpan) InstrumentationScope() instrumentation.Scope { return s.scope }

// InstrumentationLibrary é o nome antigo de InstrumentationScope.
func (s *cleanedSpan) InstrumentationLibrary() instrumentation.Scope { return s.scope }

// NOTE: mesmas regras e mesma ordem do transform/scrub do Collector.
func cleanedName(name string, attributes []attribute.KeyValue) string {
	name = httpName(name, attributes)
	name = queryPattern.ReplaceAllLiteralString(name, "")
	name = uuidPattern.ReplaceAllLiteralString(name, idPlaceholder)
	return numberPattern.ReplaceAllLiteralString(name, "/"+idPlaceholder)
}

// WHY: o span do SDK da AWS leva atributos HTTP, mas o nome dele é o da
// operação, sem dado; o rpc.method o identifica, e o nome fica.
func httpName(name string, attributes []attribute.KeyValue) string {
	values := attribute.NewSet(append([]attribute.KeyValue(nil), attributes...)...)
	route, hasRoute := values.Value(routeKey)
	if method, found := values.Value(requestMethodKey); found {
		if hasRoute {
			name = method.String() + " " + route.String()
		} else if !values.HasValue(rpcMethodKey) {
			name = method.String()
		}
	}
	if method, found := values.Value(legacyMethodKey); found {
		name = method.String()
		if hasRoute {
			name += " " + route.String()
		}
	}
	return name
}

func allowed(attributes []attribute.KeyValue) []attribute.KeyValue {
	kept := make([]attribute.KeyValue, 0, len(attributes))
	for _, item := range attributes {
		if allowedKeys[item.Key] {
			kept = append(kept, item)
		}
	}
	return kept
}

func cleanedEvents(events []sdktrace.Event) []sdktrace.Event {
	cleaned := make([]sdktrace.Event, len(events))
	for index, event := range events {
		cleaned[index] = cleanedEvent(event)
	}
	return cleaned
}

func cleanedEvent(event sdktrace.Event) sdktrace.Event {
	if event.Name != exceptionEvent {
		event.Name = otherEvent
		event.Attributes = allowed(event.Attributes)
		return event
	}
	event.Attributes = onlyExceptionType(event.Attributes)
	return event
}

func onlyExceptionType(attributes []attribute.KeyValue) []attribute.KeyValue {
	var kept []attribute.KeyValue
	for _, item := range allowed(attributes) {
		if item.Key == exceptionTypeKey {
			kept = append(kept, item)
		}
	}
	return kept
}

func cleanedLinks(links []sdktrace.Link) []sdktrace.Link {
	cleaned := make([]sdktrace.Link, len(links))
	for index, link := range links {
		link.SpanContext = withoutTraceState(link.SpanContext)
		link.Attributes = allowed(link.Attributes)
		cleaned[index] = link
	}
	return cleaned
}

func withoutTraceState(spanContext trace.SpanContext) trace.SpanContext {
	return spanContext.WithTraceState(trace.TraceState{})
}

func cleanedResource(identity *resource.Resource) *resource.Resource {
	return resource.NewWithAttributes(identity.SchemaURL(), allowed(identity.Attributes())...)
}

func cleanedScope(scope instrumentation.Scope) instrumentation.Scope {
	scope.Attributes = attribute.NewSet(allowed(scope.Attributes.ToSlice())...)
	return scope
}
