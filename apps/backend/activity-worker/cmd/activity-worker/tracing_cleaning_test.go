package main

import (
	"bytes"
	"context"
	"errors"
	"io"
	"log/slog"
	"net/http"
	"net/http/httptest"
	"strconv"
	"strings"
	"testing"

	gotracing "packages/go-tracing"

	"go.opentelemetry.io/otel/attribute"
	"go.opentelemetry.io/otel/codes"
	"go.opentelemetry.io/otel/sdk/trace/tracetest"
	"go.opentelemetry.io/otel/trace"
)

const (
	dirtySpanName = "GET /v1/pessoas/ana@example.com?token=segredo"
	dirtyCardID   = "11111111-2222-3333-4444-555555555555"
	dirtyMessage  = "falha do cartão de ana@example.com"
)

var dirtyFragments = []string{"ana@example.com", "segredo", dirtyCardID, "falha do cartão"}

func recordDirtySpan(traces *tracing) {
	parent := trace.NewSpanContext(trace.SpanContextConfig{
		TraceID:    trace.TraceID{1},
		SpanID:     trace.SpanID{1},
		TraceFlags: trace.FlagsSampled,
		Remote:     true,
	})
	ctx := trace.ContextWithRemoteSpanContext(context.Background(), parent)
	_, span := traces.provider.Tracer("cleaning-test").Start(ctx, dirtySpanName,
		trace.WithSpanKind(trace.SpanKindServer),
		trace.WithAttributes(
			attribute.String("http.request.method", "GET"),
			attribute.String("http.route", "/v1/pessoas/{id}"),
			attribute.String("url.path", "/v1/pessoas/ana@example.com/cards/"+dirtyCardID),
			attribute.String("url.query", "token=segredo"),
		))
	span.RecordError(errors.New(dirtyMessage))
	span.SetStatus(codes.Error, dirtyMessage)
	span.End()
}

func TestCleanedBatcherEntregaAoExportadorOSpanLimpo(t *testing.T) {
	exporter := tracetest.NewInMemoryExporter()
	traces := newTracing(cleanedBatcher(exporter))
	t.Cleanup(func() { _ = traces.provider.Shutdown(context.Background()) })

	recordDirtySpan(traces)
	if err := traces.provider.ForceFlush(context.Background()); err != nil {
		t.Fatalf("enviar o lote: %v", err)
	}

	spans := exporter.GetSpans()
	if len(spans) != 1 {
		t.Fatalf("spans enviados = %d, quero 1", len(spans))
	}
	span := spans[0]
	if span.Name != "GET /v1/pessoas/{id}" || span.Status.Description != "" || len(span.Attributes) != 2 {
		t.Errorf("span enviado: nome %q, status %q, atributos %v", span.Name, span.Status.Description, span.Attributes)
	}
	if len(span.Events) != 1 || len(span.Events[0].Attributes) != 1 {
		t.Fatalf("da exceção deve sobrar só o tipo: %+v", span.Events)
	}
}

func TestStartTracingEnviaAoCollectorSoSpanLimpoEDizQueALimpezaEstaLigada(t *testing.T) {
	t.Setenv("OTEL_EXPORTER_OTLP_COMPRESSION", "none")
	t.Setenv("OTEL_EXPORTER_OTLP_TRACES_COMPRESSION", "none")
	received := make(chan []byte, 1)
	collector := httptest.NewServer(http.HandlerFunc(func(_ http.ResponseWriter, r *http.Request) {
		body, _ := io.ReadAll(r.Body)
		received <- body
	}))
	t.Cleanup(collector.Close)
	output := &bytes.Buffer{}

	traces, err := startTracing(context.Background(), collector.URL, newLogger(output, slog.LevelInfo))
	if err != nil {
		t.Fatalf("erro inesperado: %v", err)
	}

	recordDirtySpan(traces)
	if err := traces.provider.Shutdown(context.Background()); err != nil {
		t.Fatalf("desligar: %v", err)
	}

	var body []byte
	select {
	case body = <-received:
	default:
		t.Fatal("nenhum span chegou ao Collector")
	}
	if !bytes.Contains(body, []byte("GET /v1/pessoas/{id}")) {
		t.Errorf("o nome limpo não chegou: %q", body)
	}
	for _, fragment := range dirtyFragments {
		if bytes.Contains(body, []byte(fragment)) {
			t.Errorf("chegou ao Collector o trecho %q", fragment)
		}
	}
	line := `"total":` + strconv.Itoa(gotracing.Attributes())
	if !strings.Contains(output.String(), `trace_cleaning_enabled`) || !strings.Contains(output.String(), line) {
		t.Errorf("linha da partida ausente: %s", output.String())
	}
}
