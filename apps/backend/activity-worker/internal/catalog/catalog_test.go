package catalog

import (
	"reflect"
	"strings"
	"testing"
	"testing/fstest"
	"time"

	"apps/backend/activity-worker/internal/core"
)

const testEntry = `{
  "name": "test.call",
  "version": 1,
  "title": "Chamada de teste",
  "description": "Entrada de teste.",
  "category": "request",
  "connectionType": "http",
  "profile": "standard",
  "safeToRepeat": true,
  "timeoutSeconds": 20,
  "heartbeatSeconds": 5,
  "retry": { "initialIntervalSeconds": 1, "backoffCoefficient": 2, "maximumIntervalSeconds": 60, "maximumAttempts": 5 },
  "input": {
    "$schema": "https://json-schema.org/draft/2020-12/schema",
    "type": "object",
    "additionalProperties": false,
    "properties": {
      "method": { "type": "string", "title": "Método", "enum": ["GET", "POST"] },
      "count": { "type": "number", "title": "Quantidade" },
      "when": { "type": "string", "title": "Quando", "format": "date" }
    },
    "required": ["method"]
  },
  "output": { "$schema": "https://json-schema.org/draft/2020-12/schema", "type": "object", "properties": {} }
}`

var testCallV1 = core.ActivityRef{Name: "test.call", Version: 1}

func entries(files map[string]string) fstest.MapFS {
	fsys := fstest.MapFS{}
	for name, content := range files {
		fsys[name] = &fstest.MapFile{Data: []byte(content)}
	}
	return fsys
}

func withField(field, value string) string {
	return strings.Replace(testEntry, field, value, 1)
}

func TestLoadLeAsEntradasEmbutidas(t *testing.T) {
	catalog, err := Load()
	if err != nil {
		t.Fatalf("Load: %v", err)
	}

	for _, ref := range []core.ActivityRef{{Name: "email.send", Version: 1}, {Name: "http.request", Version: 1}} {
		activity, found := catalog.Find(ref)
		if !found {
			t.Fatalf("%s fora do catálogo embutido", ref.TaskName())
		}
		if activity.Profile != "standard" || activity.Timeout <= activity.Heartbeat {
			t.Errorf("%s com perfil %q, prazo %v e heartbeat %v", ref.TaskName(), activity.Profile, activity.Timeout, activity.Heartbeat)
		}
	}
}

func TestParseLeAEntradaEIgnoraOMetaEsquema(t *testing.T) {
	catalog, err := Parse(entries(map[string]string{
		"test.call.v1.json":         testEntry,
		"activity-type.schema.json": `{"type": "object"}`,
	}))
	if err != nil {
		t.Fatalf("Parse: %v", err)
	}

	activity, found := catalog.Find(testCallV1)
	if !found {
		t.Fatal("test.call.v1 fora do catálogo")
	}
	want := core.ActivityType{
		Ref:            testCallV1,
		Title:          "Chamada de teste",
		Category:       core.CategoryRequest,
		ConnectionType: core.ConnectionHTTP,
		Profile:        "standard",
		SafeToRepeat:   true,
		Timeout:        20 * time.Second,
		Heartbeat:      5 * time.Second,
	}
	activity.Input = nil
	if !reflect.DeepEqual(activity, want) {
		t.Fatalf("atividade %+v, esperava %+v", activity, want)
	}
	if refs := catalog.Refs(); !reflect.DeepEqual(refs, []core.ActivityRef{testCallV1}) {
		t.Fatalf("Refs = %v", refs)
	}
}

func TestParseOrdenaAsVersoes(t *testing.T) {
	second := withField(`"version": 1`, `"version": 2`)

	catalog, err := Parse(entries(map[string]string{"test.call.v2.json": second, "test.call.v1.json": testEntry}))
	if err != nil {
		t.Fatalf("Parse: %v", err)
	}

	want := []core.ActivityRef{testCallV1, {Name: "test.call", Version: 2}}
	if refs := catalog.Refs(); !reflect.DeepEqual(refs, want) {
		t.Fatalf("Refs = %v, esperava %v", refs, want)
	}
}

func TestParseRecusaEntradaInvalida(t *testing.T) {
	cases := []struct {
		name    string
		file    string
		content string
		problem string
	}{
		{name: "JSON quebrado", file: "test.call.v1.json", content: "{", problem: "unexpected end"},
		{name: "nome diferente do arquivo", file: "outra.v1.json", content: testEntry, problem: "diferentes do nome do arquivo"},
		{name: "sem título", file: "test.call.v1.json", content: withField(`"title": "Chamada de teste"`, `"title": ""`), problem: "title vazio"},
		{name: "categoria desconhecida", file: "test.call.v1.json", content: withField(`"category": "request"`, `"category": "job"`), problem: `category "job"`},
		{name: "conexão desconhecida", file: "test.call.v1.json", content: withField(`"connectionType": "http"`, `"connectionType": "ftp"`), problem: `connectionType "ftp"`},
		{name: "sem perfil", file: "test.call.v1.json", content: withField(`"profile": "standard"`, `"profile": ""`), problem: "profile vazio"},
		{name: "prazo zero", file: "test.call.v1.json", content: withField(`"timeoutSeconds": 20`, `"timeoutSeconds": 0`), problem: "timeoutSeconds 0"},
		{name: "heartbeat igual ao prazo", file: "test.call.v1.json", content: withField(`"heartbeatSeconds": 5`, `"heartbeatSeconds": 20`), problem: "heartbeatSeconds 20"},
		{name: "sem esquema de entrada", file: "test.call.v1.json", content: `{"name":"test.call","version":1,"title":"t","category":"request","connectionType":"http","profile":"standard","timeoutSeconds":20,"heartbeatSeconds":5}`, problem: "input ausente"},
		{name: "esquema recusado pelo meta-esquema", file: "test.call.v1.json", content: withField(`"type": "object",`, `"type": 7,`), problem: "input"},
		{name: "versão grande demais", file: "test.call.v99999999999999999999.json", content: testEntry, problem: "versão"},
	}
	for _, tc := range cases {
		t.Run(tc.name, func(t *testing.T) {
			_, err := Parse(entries(map[string]string{tc.file: tc.content}))

			if err == nil || !strings.Contains(err.Error(), tc.problem) {
				t.Fatalf("Parse = %v, esperava %q", err, tc.problem)
			}
		})
	}
}

func TestParseRecusaCatalogoVazio(t *testing.T) {
	_, err := Parse(entries(map[string]string{"activity-type.schema.json": `{}`}))

	if err == nil || !strings.Contains(err.Error(), "contracts:sync-go") {
		t.Fatalf("Parse = %v", err)
	}
}

func TestInputSchemaValidate(t *testing.T) {
	catalog, err := Parse(entries(map[string]string{"test.call.v1.json": testEntry}))
	if err != nil {
		t.Fatalf("Parse: %v", err)
	}
	activity, _ := catalog.Find(testCallV1)

	cases := []struct {
		name  string
		input map[string]any
		want  []core.FieldViolation
	}{
		{name: "aceita a entrada válida", input: map[string]any{"method": "GET", "count": float64(2), "when": "2026-12-13"}},
		{name: "aponta o campo obrigatório", input: map[string]any{}, want: []core.FieldViolation{{Name: "method", Message: core.FieldRequired}}},
		{name: "aponta a entrada ausente", input: nil, want: []core.FieldViolation{{Name: "method", Message: core.FieldRequired}}},
		{name: "aponta o valor fora da lista", input: map[string]any{"method": "TRACE"}, want: []core.FieldViolation{{Name: "method", Message: core.FieldNotOption}}},
		{name: "aponta o tipo errado", input: map[string]any{"method": "GET", "count": "dois"}, want: []core.FieldViolation{{Name: "count", Message: core.FieldWrongType}}},
		{name: "aponta a data inválida", input: map[string]any{"method": "GET", "when": "13/12/2026"}, want: []core.FieldViolation{{Name: "when", Message: core.FieldBadFormat}}},
		{
			name:  "aponta o campo não previsto e junta os problemas em ordem",
			input: map[string]any{"extra": true, "count": "x"},
			want: []core.FieldViolation{
				{Name: "count", Message: core.FieldWrongType},
				{Name: "extra", Message: core.FieldUnexpected},
				{Name: "method", Message: core.FieldRequired},
			},
		},
	}
	for _, tc := range cases {
		t.Run(tc.name, func(t *testing.T) {
			if got := activity.Input.Validate(tc.input); !reflect.DeepEqual(got, tc.want) {
				t.Fatalf("Validate = %+v, esperava %+v", got, tc.want)
			}
		})
	}
}

func TestFieldNameNomeiaARaizEOsCamposAninhados(t *testing.T) {
	cases := []struct{ location, name, want string }{
		{location: "", name: "", want: rootField},
		{location: "", name: "method", want: "method"},
		{location: "header", name: "", want: "header"},
		{location: "header", name: "name", want: "header.name"},
	}
	for _, tc := range cases {
		if got := fieldName(tc.location, tc.name); got != tc.want {
			t.Errorf("fieldName(%q, %q) = %q, esperava %q", tc.location, tc.name, got, tc.want)
		}
	}
}

func TestParseDizQuandoOContratoVemDaOperacao(t *testing.T) {
	fromOperation := withField(`"safeToRepeat": true,`, `"safeToRepeat": false, "contract": "operation",`)
	for content, want := range map[string]bool{testEntry: false, fromOperation: true} {
		catalog, err := Parse(entries(map[string]string{"test.call.v1.json": content}))
		if err != nil {
			t.Fatalf("Parse: %v", err)
		}
		activity, _ := catalog.Find(testCallV1)
		if activity.ByOperation != want {
			t.Fatalf("ByOperation %v, esperava %v", activity.ByOperation, want)
		}
	}
}

func TestParseRecusaContratoDesconhecido(t *testing.T) {
	content := withField(`"safeToRepeat": true,`, `"safeToRepeat": true, "contract": "outro",`)

	_, err := Parse(entries(map[string]string{"test.call.v1.json": content}))

	if err == nil || !strings.Contains(err.Error(), `contract "outro" desconhecido`) {
		t.Fatalf("erro %v", err)
	}
}
