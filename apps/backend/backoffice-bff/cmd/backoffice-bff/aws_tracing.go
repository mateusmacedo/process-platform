package main

import (
	"context"

	"github.com/aws/aws-sdk-go-v2/aws"
	"go.opentelemetry.io/contrib/instrumentation/github.com/aws/aws-sdk-go-v2/otelaws"
	"go.opentelemetry.io/otel/attribute"
	"go.opentelemetry.io/otel/codes"
	"go.opentelemetry.io/otel/trace"
	"go.opentelemetry.io/otel/trace/noop"
)

// traceAWSCalls põe no trace do pedido cada chamada feita com esta configuração,
// com o nome do serviço e da operação.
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
	ctx, span := t.Tracer.Start(ctx, name, options...)
	anonymous := anonymousSpan{Span: span}
	return trace.ContextWithSpan(ctx, anonymous), anonymous
}

// WHY: o otelaws grava a mensagem do erro, que no provedor de identidade repete
// a conta digitada, e o id do pedido à AWS. Nada disso pode sair do processo.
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
