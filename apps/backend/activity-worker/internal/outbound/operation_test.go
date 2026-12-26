package outbound

import (
	"errors"
	"io"
	"math"
	"reflect"
	"strconv"
	"strings"
	"testing"

	"apps/backend/activity-worker/internal/core"
)

type brokenBody struct{}

func (brokenBody) Read([]byte) (int, error) { return 0, errors.New("a conexão caiu") }

func TestAnswerFailureClassificaOEstado(t *testing.T) {
	cases := map[int]struct {
		outcome core.CallOutcome
		code    string
	}{
		302: {core.CallUnanswered, CodeResponseInvalid},
		404: {core.CallRefused, CodeClientError},
		408: {core.CallRefused, CodeClientError},
		429: {core.CallNotSent, CodeThrottled},
		503: {core.CallUnanswered, CodeServerError},
	}
	for status, tc := range cases {
		t.Run(strconv.Itoa(status), func(t *testing.T) {
			requireCallError(t, AnswerFailure(status), tc.outcome, tc.code)
		})
	}
	for _, status := range []int{200, 202, 204} {
		if err := AnswerFailure(status); err != nil {
			t.Errorf("AnswerFailure(%d) = %v", status, err)
		}
	}
}

func TestInvalidOperationEInvalidValueSaoRecusas(t *testing.T) {
	requireCallError(t, InvalidOperation(), core.CallRefused, core.CodeInvalidOperation)

	failure := requireCallError(t, InvalidValue("codigo"), core.CallRefused, CodeInvalidInput)

	if want := []core.FieldViolation{{Name: "codigo", Message: core.FieldInvalid}}; !reflect.DeepEqual(failure.Fields, want) {
		t.Fatalf("campos %+v", failure.Fields)
	}
}

func TestReadResponseLeAte1MiB(t *testing.T) {
	cases := map[string]struct {
		body io.Reader
		code string
	}{
		"interrompida": {brokenBody{}, CodeNoResponse},
		"grande":       {strings.NewReader(strings.Repeat("a", maxResponseBytes+1)), CodeResponseTooLarge},
	}
	for name, tc := range cases {
		t.Run(name, func(t *testing.T) {
			_, err := ReadResponse(tc.body)

			requireCallError(t, err, core.CallUnanswered, tc.code)
		})
	}
	if content, err := ReadResponse(strings.NewReader(strings.Repeat("a", maxResponseBytes))); err != nil || len(content) != maxResponseBytes {
		t.Fatalf("no limite: %d, %v", len(content), err)
	}
}

func TestDeclaredOutputFicaSoComODeclarado(t *testing.T) {
	fields := []core.OperationField{{Name: "reserva", Type: core.FieldText, Required: true}, {Name: "saldo", Type: core.FieldNumber}}

	got, err := DeclaredOutput(fields, map[string]any{"reserva": "R-1", "interno": "x", "saldo": nil})

	if want := map[string]any{"reserva": "R-1"}; err != nil || !reflect.DeepEqual(got, want) {
		t.Fatalf("DeclaredOutput = %+v, %v", got, err)
	}
}

func TestDeclaredOutputRecusaOQueNaoSeGuarda(t *testing.T) {
	text := []core.OperationField{{Name: "reserva", Type: core.FieldText, Required: true}}
	number := []core.OperationField{{Name: "saldo", Type: core.FieldNumber}}
	cases := map[string]struct {
		fields []core.OperationField
		values map[string]any
		code   string
	}{
		"fora do contrato": {text, map[string]any{}, CodeResponseInvalid},
		"grande":           {text, map[string]any{"reserva": strings.Repeat("a", maxOutputBytes)}, CodeResponseTooLarge},
		"sem JSON":         {number, map[string]any{"saldo": math.Inf(1)}, CodeResponseInvalid},
	}
	for name, tc := range cases {
		t.Run(name, func(t *testing.T) {
			_, err := DeclaredOutput(tc.fields, tc.values)

			requireCallError(t, err, core.CallUnanswered, tc.code)
		})
	}
}

func TestFieldNamesResumeAListaLonga(t *testing.T) {
	violations := make([]core.FieldViolation, 0, 7)
	for _, name := range []string{"a", "b", "c", "d", "e", "f", "g"} {
		violations = append(violations, core.FieldViolation{Name: name})
	}

	if got := fieldNames(violations); got != "campos: a, b, c, d, e e mais 2" {
		t.Fatalf("resumo %q", got)
	}
}

func TestPlainTextEscreveONumeroSemExpoente(t *testing.T) {
	cases := map[string]any{"texto": "texto", "1000000000000000000000": 1e21, "0.1": 0.1, "true": true, "": nil}
	for want, value := range cases {
		if got := PlainText(value); got != want {
			t.Errorf("PlainText(%v) = %q, esperava %q", value, got, want)
		}
	}
}
