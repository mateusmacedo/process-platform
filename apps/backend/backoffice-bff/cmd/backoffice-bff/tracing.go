package main

import (
	"context"
	"fmt"
	"log/slog"
	"net/http"
	"net/url"
	"path"
	"time"

	gotracing "packages/go-tracing"

	"go.opentelemetry.io/contrib/instrumentation/net/http/otelhttp"
	"go.opentelemetry.io/otel"
	"go.opentelemetry.io/otel/attribute"
	"go.opentelemetry.io/otel/exporters/otlp/otlptrace/otlptracehttp"
	"go.opentelemetry.io/otel/propagation"
	"go.opentelemetry.io/otel/sdk/resource"
	sdktrace "go.opentelemetry.io/otel/sdk/trace"
	"go.opentelemetry.io/otel/trace"
)

const (
	serviceName       = "backoffice-bff"
	otlpTracesPath    = "v1/traces"
	traceFlushTimeout = 3 * time.Second
)

// WHY: o health check chega a cada poucos segundos, e o canal de tempo real
// dura minutos.
var untracedPaths = map[string]bool{
	healthPath:         true,
	ownHealthPath:      true,
	realtimeStreamPath: true,
}

// tracing instrumenta o servidor e os clientes; nil é o tracing desligado.
//
// NOTE: o provedor e os propagadores são passados a cada peça. De global, só o
// tratador de erro do SDK, que sem ele escreveria fora do log JSON.
type tracing struct {
	provider *sdktrace.TracerProvider
}

// WHY: o envio em lote não atrasa o pedido nem depende do Collector; o que está
// na fila sai no desligamento do container.
func startTracing(ctx context.Context, endpoint string) (*tracing, error) {
	if endpoint == "" {
		return nil, nil
	}
	tracesURL, err := url.JoinPath(endpoint, otlpTracesPath)
	if err != nil {
		return nil, fmt.Errorf("montar o endereço dos traces: %w", err)
	}
	exporter, err := otlptracehttp.New(ctx, otlptracehttp.WithEndpointURL(tracesURL))
	if err != nil {
		return nil, fmt.Errorf("criar o exportador de traces: %w", err)
	}
	otel.SetErrorHandler(otel.ErrorHandlerFunc(logTraceFailure))
	slog.Info("trace_cleaning_enabled", "total", gotracing.Attributes())
	return newTracing(cleanedBatcher(exporter)), nil
}

// WHY: o span sai do serviço sem endereço, query, identificador nem texto
// livre, antes de chegar ao Collector.
func cleanedBatcher(exporter sdktrace.SpanExporter) sdktrace.TracerProviderOption {
	return sdktrace.WithBatcher(gotracing.Cleaned(exporter))
}

func newTracing(processor sdktrace.TracerProviderOption) *tracing {
	identity := resource.NewSchemaless(attribute.String("service.name", serviceName))
	return &tracing{provider: sdktrace.NewTracerProvider(
		processor,
		sdktrace.WithResource(identity),
		sdktrace.WithSampler(sdktrace.ParentBased(serverRootSampler{})),
	)}
}

func logTraceFailure(err error) {
	slog.Warn("trace_export_failed", "error", err)
}

// WHY: só o pedido atendido começa um trace. A chamada feita fora de um pedido
// rastreado sai com traceparent não amostrado, e o serviço chamado, que segue a
// decisão de quem chama, também não grava span.
type serverRootSampler struct{}

func (serverRootSampler) ShouldSample(parameters sdktrace.SamplingParameters) sdktrace.SamplingResult {
	if parameters.Kind == trace.SpanKindServer {
		return sdktrace.AlwaysSample().ShouldSample(parameters)
	}
	return sdktrace.NeverSample().ShouldSample(parameters)
}

func (serverRootSampler) Description() string { return "ServerRootsOnly" }

// WHY: o propagador vazio não extrai nada: o navegador não escolhe o pai, o id
// do trace nem o tracestate.
func (t *tracing) handler(next http.Handler) http.Handler {
	if t == nil {
		return next
	}
	return otelhttp.NewHandler(next, serviceName,
		otelhttp.WithTracerProvider(t.provider),
		otelhttp.WithPropagators(propagation.NewCompositeTextMapPropagator()),
		otelhttp.WithFilter(isTracedRequest),
		otelhttp.WithRouteTracking(),
	)
}

func isTracedRequest(r *http.Request) bool {
	return !untracedPaths[path.Clean(r.URL.Path)]
}

// WHY: só tracecontext na saída, sem baggage. O cliente do provedor de
// identidade não passa por aqui.
func (t *tracing) client(client *http.Client) *http.Client {
	if t == nil {
		return client
	}
	traced := *client
	traced.Transport = otelhttp.NewTransport(client.Transport,
		otelhttp.WithTracerProvider(t.provider),
		otelhttp.WithPropagators(propagation.TraceContext{}),
	)
	return &traced
}

// shutdown envia o que está na fila, dentro do prazo.
func (t *tracing) shutdown(ctx context.Context) error {
	if t == nil {
		return nil
	}
	flushCtx, cancel := context.WithTimeout(ctx, traceFlushTimeout)
	defer cancel()
	return t.provider.Shutdown(flushCtx)
}
