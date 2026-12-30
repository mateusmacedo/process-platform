package main

import (
	"context"
	"fmt"
	"log/slog"
	"net/http"
	"net/url"
	"time"

	gotracing "packages/go-tracing"

	"github.com/aws/aws-sdk-go-v2/aws"
	"go.opentelemetry.io/contrib/instrumentation/github.com/aws/aws-sdk-go-v2/otelaws"
	"go.opentelemetry.io/contrib/instrumentation/net/http/otelhttp"
	"go.opentelemetry.io/otel"
	"go.opentelemetry.io/otel/attribute"
	"go.opentelemetry.io/otel/codes"
	"go.opentelemetry.io/otel/exporters/otlp/otlptrace/otlptracehttp"
	"go.opentelemetry.io/otel/propagation"
	"go.opentelemetry.io/otel/sdk/resource"
	sdktrace "go.opentelemetry.io/otel/sdk/trace"
	"go.opentelemetry.io/otel/trace"
	"go.opentelemetry.io/otel/trace/noop"
	"go.temporal.io/sdk/contrib/opentelemetry"
	"go.temporal.io/sdk/interceptor"
)

const (
	serviceName       = "activity-worker"
	otlpTracesPath    = "v1/traces"
	traceFlushTimeout = 3 * time.Second
)

// tracing instrumenta as atividades e a conferência de campo; nil é o tracing
// desligado.
type tracing struct {
	provider *sdktrace.TracerProvider
}

// WHY: o envio em lote não atrasa a atividade nem depende do Collector; o que
// está na fila sai no desligamento do container.
func startTracing(ctx context.Context, endpoint string, logger *slog.Logger) (*tracing, error) {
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
	otel.SetErrorHandler(otel.ErrorHandlerFunc(func(err error) {
		logger.Warn("trace_export_failed", "error", err)
	}))
	logger.Info("trace_cleaning_enabled", "total", gotracing.Attributes())
	return newTracing(cleanedBatcher(exporter)), nil
}

// WHY: o span sai do serviço sem endereço, query, identificador nem texto
// livre, antes de chegar ao Collector.
func cleanedBatcher(exporter sdktrace.SpanExporter) sdktrace.TracerProviderOption {
	return sdktrace.WithBatcher(gotracing.Cleaned(exporter))
}

// WHY: o worker nunca abre um trace. A atividade só é amostrada quando o
// workflow que a agendou já vinha num trace amostrado.
func newTracing(processor sdktrace.TracerProviderOption) *tracing {
	identity := resource.NewSchemaless(attribute.String("service.name", serviceName))
	return &tracing{provider: sdktrace.NewTracerProvider(
		processor,
		sdktrace.WithResource(identity),
		sdktrace.WithSampler(sdktrace.ParentBased(sdktrace.NeverSample())),
	)}
}

// WHY: o interceptor vai só no worker: o SDK já o aplica às chamadas do
// cliente dele, e registrá-lo nos dois duplica os spans.
func (t *tracing) interceptors() ([]interceptor.WorkerInterceptor, error) {
	if t == nil {
		return nil, nil
	}
	tracingInterceptor, err := opentelemetry.NewTracingInterceptor(opentelemetry.TracerOptions{
		Tracer:            t.provider.Tracer(serviceName),
		TextMapPropagator: propagation.TraceContext{},
		DisableBaggage:    true,
		SpanStarter:       startAnonymousSpan,
	})
	if err != nil {
		return nil, fmt.Errorf("criar o interceptor de traces: %w", err)
	}
	return []interceptor.WorkerInterceptor{tracingInterceptor}, nil
}

// traceAWSCalls põe no trace da atividade cada chamada feita com esta
// configuração, com o nome do serviço e da operação.
func (t *tracing) traceAWSCalls(awsConfig *aws.Config) {
	if t == nil {
		return
	}
	otelaws.AppendMiddlewares(&awsConfig.APIOptions, otelaws.WithTracerProvider(anonymousProvider{t.provider}))
}

type anonymousProvider struct{ trace.TracerProvider }

func (p anonymousProvider) Tracer(name string, options ...trace.TracerOption) trace.Tracer {
	return anonymousTracer{p.TracerProvider.Tracer(name, options...)}
}

type anonymousTracer struct{ trace.Tracer }

func (t anonymousTracer) Start(ctx context.Context, name string, options ...trace.SpanStartOption) (context.Context, trace.Span) {
	span := startAnonymousSpan(ctx, t.Tracer, name, options...)
	return trace.ContextWithSpan(ctx, span), span
}

func startAnonymousSpan(ctx context.Context, tracer trace.Tracer, name string, options ...trace.SpanStartOption) trace.Span {
	_, span := tracer.Start(ctx, name, options...)
	return anonymousSpan{Span: span, discarded: noop.Span{}}
}

// WHY: o interceptor grava ids de workflow e de atividade nos atributos e a
// mensagem do erro no status e num evento; o otelaws, o id do pedido à AWS e a
// mensagem, que cita o segredo ou a tabela. Nada disso pode sair do processo.
type anonymousSpan struct {
	trace.Span
	discarded noop.Span
}

func (s anonymousSpan) SetAttributes(attributes ...attribute.KeyValue) {
	s.discarded.SetAttributes(attributes...)
}

func (s anonymousSpan) RecordError(err error, options ...trace.EventOption) {
	s.discarded.RecordError(err, options...)
}

func (s anonymousSpan) SetStatus(code codes.Code, _ string) {
	s.Span.SetStatus(code, "")
}

// flush envia o que está na fila, dentro do prazo.
//
// WHY: a falha na descarga perde traces, e não trabalho, por isso só avisa.
func (t *tracing) flush(ctx context.Context, logger *slog.Logger) {
	if t == nil {
		return
	}
	flushCtx, cancel := context.WithTimeout(context.WithoutCancel(ctx), traceFlushTimeout)
	defer cancel()
	if err := t.provider.Shutdown(flushCtx); err != nil {
		logger.Warn("trace_export_failed", "error", err)
	}
}

// traceHandler acrescenta a cada registro o traceId e o spanId do span ativo no
// context.
//
// WHY: o span não amostrado também tem contexto válido, com um id que não chega
// ao Tempo.
type traceHandler struct{ slog.Handler }

func (h traceHandler) Handle(ctx context.Context, record slog.Record) error {
	if span := trace.SpanContextFromContext(ctx); span.IsSampled() {
		record.AddAttrs(
			slog.String("traceId", span.TraceID().String()),
			slog.String("spanId", span.SpanID().String()),
		)
	}
	return h.Handler.Handle(ctx, record)
}

func (h traceHandler) WithAttrs(attrs []slog.Attr) slog.Handler {
	return traceHandler{h.Handler.WithAttrs(attrs)}
}

func (h traceHandler) WithGroup(name string) slog.Handler {
	return traceHandler{h.Handler.WithGroup(name)}
}

// handler continua o trace do task na conferência de campo; o health fica sem
// span, porque chega a cada poucos segundos.
func (t *tracing) handler(next http.Handler) http.Handler {
	if t == nil {
		return next
	}
	return otelhttp.NewHandler(next, serviceName,
		otelhttp.WithTracerProvider(t.provider),
		otelhttp.WithPropagators(propagation.TraceContext{}),
		otelhttp.WithFilter(func(r *http.Request) bool { return r.URL.Path != healthPath }),
		otelhttp.WithRouteTracking(),
	)
}

// serviceTransport repassa o trace a outro serviço da plataforma.
//
// WHY: o cliente da API externa e o do provedor de identidade não passam por
// aqui: quem é de fora não recebe contexto de trace.
func (t *tracing) serviceTransport() http.RoundTripper {
	if t == nil {
		return http.DefaultTransport
	}
	return otelhttp.NewTransport(http.DefaultTransport,
		otelhttp.WithTracerProvider(t.provider),
		otelhttp.WithPropagators(propagation.TraceContext{}),
	)
}
