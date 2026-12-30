package gotracing

import (
	"context"
	"encoding/json"
	"errors"
	"os"
	"strings"
	"testing"

	"go.opentelemetry.io/otel/attribute"
	"go.opentelemetry.io/otel/codes"
	"go.opentelemetry.io/otel/sdk/instrumentation"
	"go.opentelemetry.io/otel/sdk/resource"
	sdktrace "go.opentelemetry.io/otel/sdk/trace"
	"go.opentelemetry.io/otel/sdk/trace/tracetest"
	"go.opentelemetry.io/otel/trace"
)

const (
	casesFile = "../contracts/conformance/span-cleaning-cases.json"
	listFile  = "../contracts/telemetry/span-attributes.json"
)

type caseSpan struct {
	Name             string         `json:"name"`
	Attributes       map[string]any `json:"attributes"`
	TraceState       string         `json:"traceState"`
	ParentTraceState string         `json:"parentTraceState"`
	Status           struct {
		Code        string `json:"code"`
		Description string `json:"description"`
	} `json:"status"`
	Events []struct {
		Name       string         `json:"name"`
		Attributes map[string]any `json:"attributes"`
	} `json:"events"`
	Links []struct {
		TraceState string         `json:"traceState"`
		Attributes map[string]any `json:"attributes"`
	} `json:"links"`
	Resource map[string]any `json:"resource"`
	Scope    struct {
		Name       string         `json:"name"`
		Version    string         `json:"version"`
		Attributes map[string]any `json:"attributes"`
	} `json:"scope"`
}

type spanView struct {
	Name             string
	StatusCode       codes.Code
	StatusText       string
	TraceState       string
	ParentTraceState string
	Attributes       string
	Events           []string
	Links            []string
	Resource         string
	Scope            string
}

func TestCleanedCumpreOsCasosDeConformidade(t *testing.T) {
	var file struct {
		Cases []struct {
			Name     string   `json:"name"`
			Span     caseSpan `json:"span"`
			Expected caseSpan `json:"expected"`
		} `json:"cases"`
	}
	readJSON(t, casesFile, &file)
	if len(file.Cases) == 0 {
		t.Fatal("nenhum caso lido")
	}

	for _, item := range file.Cases {
		t.Run(item.Name, func(t *testing.T) {
			exporter := tracetest.NewInMemoryExporter()

			err := Cleaned(exporter).ExportSpans(context.Background(),
				[]sdktrace.ReadOnlySpan{snapshot(t, item.Span)})
			if err != nil {
				t.Fatalf("exportar: %v", err)
			}

			sent := exporter.GetSpans().Snapshots()
			if len(sent) != 1 {
				t.Fatalf("spans enviados = %d, quero 1", len(sent))
			}
			assertSameView(t, view(sent[0]), view(snapshot(t, item.Expected)))
			assertNothingDropped(t, sent[0])
		})
	}
}

func TestCleanedEntregaOSpanLimpoPeloNomeAntigoDoEscopo(t *testing.T) {
	var input caseSpan
	input.Name = "executar"
	input.Scope.Name = "instrumentacao"
	input.Scope.Attributes = map[string]any{"owner": "ana@example.com"}

	cleaned := clean(snapshot(t, input)).(*cleanedSpan)

	library := cleaned.InstrumentationLibrary()
	if library.Name != "instrumentacao" || library.Attributes.Len() != 0 {
		t.Errorf("escopo pelo nome antigo = %+v", library)
	}
}

func TestExportSpansDescartaSoOSpanQueFalhaAoLimpar(t *testing.T) {
	exporter := tracetest.NewInMemoryExporter()
	broken := brokenSpan{}

	err := Cleaned(exporter).ExportSpans(context.Background(),
		[]sdktrace.ReadOnlySpan{named(t, "primeiro"), broken, named(t, "segundo")})

	if err == nil || !strings.Contains(err.Error(), "descartou 1 span(s)") {
		t.Fatalf("erro = %v, quero a contagem do descarte", err)
	}
	sent := exporter.GetSpans()
	if len(sent) != 2 || sent[0].Name != "primeiro" || sent[1].Name != "segundo" {
		t.Errorf("spans enviados = %+v", sent)
	}
}

func TestExportSpansNaoChamaOExportadorQuandoTudoFalha(t *testing.T) {
	exporter := &countingExporter{}

	err := Cleaned(exporter).ExportSpans(context.Background(),
		[]sdktrace.ReadOnlySpan{brokenSpan{}, brokenSpan{}})

	if err == nil || !strings.Contains(err.Error(), "descartou 2 span(s)") {
		t.Fatalf("erro = %v, quero a contagem do descarte", err)
	}
	if exporter.calls != 0 {
		t.Errorf("chamadas ao exportador = %d, quero 0", exporter.calls)
	}
}

func TestExportSpansJuntaOErroDoEnvioAoDoDescarte(t *testing.T) {
	unreachable := errors.New("collector fora do ar")
	exporter := &countingExporter{failure: unreachable}

	err := Cleaned(exporter).ExportSpans(context.Background(),
		[]sdktrace.ReadOnlySpan{named(t, "executar"), brokenSpan{}})

	if !errors.Is(err, unreachable) || !strings.Contains(err.Error(), "descartou 1 span(s)") {
		t.Errorf("erro = %v, quero o do envio e o do descarte", err)
	}
}

func TestAttributesContaAListaDaFonteUnica(t *testing.T) {
	var file struct {
		Attributes []attribute.Key `json:"attributes"`
	}
	readJSON(t, listFile, &file)

	if Attributes() != len(file.Attributes) {
		t.Errorf("chaves = %d, a fonte tem %d", Attributes(), len(file.Attributes))
	}
	for _, key := range file.Attributes {
		if !allowedKeys[key] {
			t.Errorf("chave %q da fonte fora da lista embutida", key)
		}
	}
}

func TestReadKeysRecusaListaIlegivelOuVazia(t *testing.T) {
	cases := map[string]string{
		"não é JSON":      "{",
		"lista vazia":     `{"attributes":[]}`,
		"sem a chave":     `{}`,
		"tipo inesperado": `{"attributes":"service.name"}`,
	}
	for name, content := range cases {
		t.Run(name, func(t *testing.T) {
			if keys, err := readKeys([]byte(content)); err == nil {
				t.Errorf("chaves = %v, quero erro", keys)
			}
		})
	}
}

func TestMustReadKeysDerrubaAPartidaComListaIlegivel(t *testing.T) {
	defer func() {
		if recover() == nil {
			t.Error("a lista ilegível não derrubou a partida")
		}
	}()
	mustReadKeys([]byte("{"))
}

type brokenSpan struct{ sdktrace.ReadOnlySpan }

type countingExporter struct {
	calls   int
	failure error
}

func (e *countingExporter) ExportSpans(context.Context, []sdktrace.ReadOnlySpan) error {
	e.calls++
	return e.failure
}

func (e *countingExporter) Shutdown(context.Context) error { return nil }

func readJSON(t *testing.T, path string, target any) {
	t.Helper()
	content, err := os.ReadFile(path)
	if err != nil {
		t.Fatalf("ler %s: %v", path, err)
	}
	if err := json.Unmarshal(content, target); err != nil {
		t.Fatalf("interpretar %s: %v", path, err)
	}
}

func named(t *testing.T, name string) sdktrace.ReadOnlySpan {
	t.Helper()
	return snapshot(t, caseSpan{Name: name})
}

func snapshot(t *testing.T, input caseSpan) sdktrace.ReadOnlySpan {
	t.Helper()
	stub := tracetest.SpanStub{
		Name:        input.Name,
		SpanContext: spanContext(t, 1, input.TraceState),
		Parent:      spanContext(t, 2, input.ParentTraceState),
		Attributes:  keyValues(t, input.Attributes),
		Status:      sdktrace.Status{Code: statusCode(t, input.Status.Code), Description: input.Status.Description},
		Resource:    resource.NewSchemaless(keyValues(t, input.Resource)...),
		InstrumentationScope: instrumentation.Scope{
			Name:       input.Scope.Name,
			Version:    input.Scope.Version,
			Attributes: attribute.NewSet(keyValues(t, input.Scope.Attributes)...),
		},
	}
	for _, event := range input.Events {
		stub.Events = append(stub.Events, sdktrace.Event{Name: event.Name, Attributes: keyValues(t, event.Attributes)})
	}
	for _, link := range input.Links {
		stub.Links = append(stub.Links, sdktrace.Link{
			SpanContext: spanContext(t, 3, link.TraceState),
			Attributes:  keyValues(t, link.Attributes),
		})
	}
	return stub.Snapshot()
}

func spanContext(t *testing.T, id byte, traceState string) trace.SpanContext {
	t.Helper()
	state, err := trace.ParseTraceState(traceState)
	if err != nil {
		t.Fatalf("tracestate %q: %v", traceState, err)
	}
	return trace.NewSpanContext(trace.SpanContextConfig{
		TraceID:    trace.TraceID{id},
		SpanID:     trace.SpanID{id},
		TraceState: state,
	})
}

func statusCode(t *testing.T, name string) codes.Code {
	t.Helper()
	known := map[string]codes.Code{"": codes.Unset, "UNSET": codes.Unset, "OK": codes.Ok, "ERROR": codes.Error}
	code, found := known[name]
	if !found {
		t.Fatalf("código de status desconhecido: %q", name)
	}
	return code
}

func keyValues(t *testing.T, values map[string]any) []attribute.KeyValue {
	t.Helper()
	pairs := make([]attribute.KeyValue, 0, len(values))
	for key, value := range values {
		switch typed := value.(type) {
		case string:
			pairs = append(pairs, attribute.String(key, typed))
		case float64:
			pairs = append(pairs, attribute.Int(key, int(typed)))
		default:
			t.Fatalf("atributo %q de tipo não previsto: %T", key, value)
		}
	}
	return pairs
}

func view(span sdktrace.ReadOnlySpan) spanView {
	scope := span.InstrumentationScope()
	result := spanView{
		Name:             span.Name(),
		StatusCode:       span.Status().Code,
		StatusText:       span.Status().Description,
		TraceState:       span.SpanContext().TraceState().String(),
		ParentTraceState: span.Parent().TraceState().String(),
		Attributes:       encoded(span.Attributes()),
		Resource:         encoded(span.Resource().Attributes()),
		Scope:            scope.Name + " " + scope.Version + " " + encoded(scope.Attributes.ToSlice()),
	}
	for _, event := range span.Events() {
		result.Events = append(result.Events, event.Name+" "+encoded(event.Attributes))
	}
	for _, link := range span.Links() {
		result.Links = append(result.Links, link.SpanContext.TraceState().String()+" "+encoded(link.Attributes))
	}
	return result
}

// WHY: o conjunto ordena as chaves, e a comparação não depende da ordem do mapa.
func encoded(pairs []attribute.KeyValue) string {
	set := attribute.NewSet(append([]attribute.KeyValue(nil), pairs...)...)
	return set.Encoded(attribute.DefaultEncoder())
}

func assertSameView(t *testing.T, got, want spanView) {
	t.Helper()
	gotJSON, _ := json.Marshal(got)
	wantJSON, _ := json.Marshal(want)
	if string(gotJSON) != string(wantJSON) {
		t.Errorf("span limpo:\n%s\nquero:\n%s", gotJSON, wantJSON)
	}
}

func assertNothingDropped(t *testing.T, span sdktrace.ReadOnlySpan) {
	t.Helper()
	if span.DroppedAttributes() != 0 || span.DroppedEvents() != 0 || span.DroppedLinks() != 0 {
		t.Errorf("descartados: atributos %d, eventos %d, links %d",
			span.DroppedAttributes(), span.DroppedEvents(), span.DroppedLinks())
	}
}
