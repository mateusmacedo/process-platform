package main

import (
	"bytes"
	"context"
	"errors"
	"log/slog"
	"net"
	"net/http"
	"net/http/httptest"
	"strings"
	"testing"
	"time"

	"go.opentelemetry.io/otel"
	sdktrace "go.opentelemetry.io/otel/sdk/trace"
	"go.opentelemetry.io/otel/sdk/trace/tracetest"
	commonpb "go.temporal.io/api/common/v1"
	"go.temporal.io/sdk/activity"
	"go.temporal.io/sdk/testsuite"
	"go.temporal.io/sdk/worker"
)

// NOTE: javaHeader são os bytes que o run-worker grava no cabeçalho do
// Temporal, no formato W3C e com o id de trace marcado como aleatório.
const (
	javaTraceID    = "0af7651916cd43dd8448eb211c80319c"
	javaSpanID     = "b7ad6b7169203331"
	javaHeader     = `{"traceparent":"00-` + javaTraceID + "-" + javaSpanID + `-03"}`
	temporalHeader = "_tracer-data"
	probeActivity  = "probe.v1"
)

func inMemoryTracing(t *testing.T) (*tracing, *tracetest.InMemoryExporter) {
	t.Helper()
	exporter := tracetest.NewInMemoryExporter()
	return newTracing(sdktrace.WithSyncer(exporter)), exporter
}

func runTracedActivity(t *testing.T, traces *tracing, header string, probe func(context.Context) error) error {
	t.Helper()
	var suite testsuite.WorkflowTestSuite
	if header != "" {
		payload := &commonpb.Payload{Metadata: map[string][]byte{"encoding": []byte("json/plain")}, Data: []byte(header)}
		suite.SetHeader(&commonpb.Header{Fields: map[string]*commonpb.Payload{temporalHeader: payload}})
	}
	interceptors, err := traces.interceptors()
	if err != nil {
		t.Fatalf("criar os interceptors: %v", err)
	}
	env := suite.NewTestActivityEnvironment()
	env.SetWorkerOptions(worker.Options{Interceptors: interceptors})
	env.RegisterActivityWithOptions(probe, activity.RegisterOptions{Name: probeActivity})
	_, err = env.ExecuteActivity(probeActivity)
	return err
}

func succeed(context.Context) error { return nil }

func TestAtividadeContinuaOTraceQueORunWorkerGravouSemIdsNemMensagemDeErro(t *testing.T) {
	traces, exporter := inMemoryTracing(t)
	var out bytes.Buffer
	logger := newLogger(&out, slog.LevelInfo).With("activity", probeActivity).WithGroup("probe")
	probe := func(ctx context.Context) error {
		logger.InfoContext(ctx, "probe")
		return errors.New("segredo do destino")
	}

	err := runTracedActivity(t, traces, javaHeader, probe)

	if err == nil {
		t.Fatal("a atividade devia falhar")
	}
	spans := exporter.GetSpans()
	if len(spans) != 1 {
		t.Fatalf("esperava um span, veio %d", len(spans))
	}
	span := spans[0]
	if span.Name != "RunActivity:"+probeActivity {
		t.Fatalf("nome %q", span.Name)
	}
	if span.SpanContext.TraceID().String() != javaTraceID || span.Parent.SpanID().String() != javaSpanID {
		t.Fatalf("trace %s, pai %s", span.SpanContext.TraceID(), span.Parent.SpanID())
	}
	if len(span.Attributes) != 0 || len(span.Events) != 0 || span.Status.Description != "" {
		t.Fatalf("o span levou dado: %v %v %q", span.Attributes, span.Events, span.Status.Description)
	}
	for _, want := range []string{`"traceId":"` + javaTraceID + `"`, `"spanId":"` + span.SpanContext.SpanID().String() + `"`} {
		if !strings.Contains(out.String(), want) {
			t.Fatalf("a linha de log não tem %s: %s", want, out.String())
		}
	}
}

func TestAtividadeSemContextoNaoAbreTrace(t *testing.T) {
	traces, exporter := inMemoryTracing(t)
	var out bytes.Buffer
	logger := newLogger(&out, slog.LevelInfo)
	probe := func(ctx context.Context) error {
		logger.InfoContext(ctx, "probe")
		return nil
	}

	if err := runTracedActivity(t, traces, "", probe); err != nil {
		t.Fatalf("erro inesperado: %v", err)
	}

	if spans := exporter.GetSpans(); len(spans) != 0 {
		t.Fatalf("o worker abriu um trace: %v", spans)
	}
	if strings.Contains(out.String(), "traceId") {
		t.Fatalf("a linha cita um trace que não existe: %s", out.String())
	}
}

func TestStartTracingSemEnderecoNaoMontaNada(t *testing.T) {
	logger := newLogger(&bytes.Buffer{}, slog.LevelInfo)

	traces, err := startTracing(context.Background(), "", logger)

	if traces != nil || err != nil {
		t.Fatalf("tracing %v, erro %v", traces, err)
	}
	interceptors, err := traces.interceptors()
	if interceptors != nil || err != nil {
		t.Fatalf("interceptors %v, erro %v", interceptors, err)
	}
	traces.flush(context.Background(), logger)
}

func TestStartTracingRecusaEnderecoQueNaoEUmaURL(t *testing.T) {
	_, err := startTracing(context.Background(), "http://%zz", newLogger(&bytes.Buffer{}, slog.LevelInfo))

	if err == nil {
		t.Fatal("esperava erro")
	}
}

func TestFalhaDeEnvioDoSDKViraAvisoNoLog(t *testing.T) {
	var out bytes.Buffer
	traces, err := startTracing(context.Background(), closedPortURL(t), newLogger(&out, slog.LevelInfo))
	if err != nil {
		t.Fatalf("erro inesperado: %v", err)
	}
	t.Cleanup(func() { traces.flush(context.Background(), newLogger(&bytes.Buffer{}, slog.LevelInfo)) })

	otel.Handle(errors.New("collector indisponível"))

	if !strings.Contains(out.String(), `"trace_export_failed"`) {
		t.Fatalf("log sem o aviso: %s", out.String())
	}
}

func closedPortURL(t *testing.T) string {
	t.Helper()
	listener, err := net.Listen("tcp", "127.0.0.1:0")
	if err != nil {
		t.Fatalf("reservar uma porta: %v", err)
	}
	address := listener.Addr().String()
	_ = listener.Close()
	return "http://" + address
}

func silentCollectorURL(t *testing.T) string {
	t.Helper()
	release := make(chan struct{})
	collector := httptest.NewServer(http.HandlerFunc(func(http.ResponseWriter, *http.Request) { <-release }))
	t.Cleanup(collector.Close)
	t.Cleanup(func() { close(release) })
	return collector.URL
}

func TestTracingComOCollectorForaDoArNaoAtrasaAAtividadeERespeitaOPrazoNoDesligamento(t *testing.T) {
	collectors := map[string]func(*testing.T) string{
		"recusa a conexão":      closedPortURL,
		"aceita e não responde": silentCollectorURL,
	}
	for name, collectorURL := range collectors {
		t.Run(name, func(t *testing.T) {
			var out bytes.Buffer
			logger := newLogger(&out, slog.LevelInfo)
			traces, err := startTracing(context.Background(), collectorURL(t), logger)
			if err != nil {
				t.Fatalf("erro inesperado: %v", err)
			}
			started := time.Now()

			err = runTracedActivity(t, traces, javaHeader, succeed)

			if err != nil || time.Since(started) > 2*time.Second {
				t.Fatalf("a atividade esperou o Collector: %v, %s", err, time.Since(started))
			}
			flushing := time.Now()
			traces.flush(context.Background(), logger)
			if elapsed := time.Since(flushing); elapsed > traceFlushTimeout+time.Second {
				t.Fatalf("a descarga passou do prazo: %s", elapsed)
			}
			if !strings.Contains(out.String(), "trace_export_failed") {
				t.Fatalf("a falha do envio não foi avisada: %s", out.String())
			}
		})
	}
}

func TestDesligamentoEnviaAoCollectorOsSpansPendentes(t *testing.T) {
	received := make(chan string, 1)
	collector := httptest.NewServer(http.HandlerFunc(func(_ http.ResponseWriter, r *http.Request) {
		received <- r.URL.Path
	}))
	t.Cleanup(collector.Close)
	logger := newLogger(&bytes.Buffer{}, slog.LevelInfo)
	traces, err := startTracing(context.Background(), collector.URL, logger)
	if err != nil {
		t.Fatalf("erro inesperado: %v", err)
	}
	if err := runTracedActivity(t, traces, javaHeader, succeed); err != nil {
		t.Fatalf("erro inesperado: %v", err)
	}
	cancelled, cancel := context.WithCancel(context.Background())
	cancel()

	traces.flush(cancelled, logger)

	select {
	case path := <-received:
		if path != "/v1/traces" {
			t.Fatalf("caminho %q", path)
		}
	default:
		t.Fatal("nenhum span chegou ao Collector")
	}
}
