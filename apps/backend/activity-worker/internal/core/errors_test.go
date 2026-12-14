package core

import (
	"errors"
	"testing"
)

func TestActivityErrorDescreveAFalhaEExpoeACausa(t *testing.T) {
	cause := errors.New("tabela indisponível")
	cases := []struct {
		name string
		err  *ActivityError
		text string
	}{
		{name: "sem causa", err: failed(CodeInvalidInput, "Entrada inválida.", nil), text: "failed invalid_input: Entrada inválida."},
		{name: "com causa", err: transient(CodeStoreUnavailable, "Indisponível.", cause), text: "transient store_unavailable: Indisponível.: tabela indisponível"},
		{name: "incerta", err: uncertain(CodeEffectUncertain, "Talvez.", nil), text: "uncertain effect_uncertain: Talvez."},
	}
	for _, tc := range cases {
		t.Run(tc.name, func(t *testing.T) {
			if tc.err.Error() != tc.text {
				t.Fatalf("Error() = %q, esperava %q", tc.err.Error(), tc.text)
			}
			if errors.Is(tc.err, cause) != (tc.err.Cause != nil) {
				t.Fatalf("Unwrap de %v", tc.err)
			}
		})
	}
}

func TestCallErrorDescreveAFalhaEExpoeACausa(t *testing.T) {
	cause := errors.New("connection reset")
	withCause := &CallError{Outcome: CallUnanswered, Code: "http_reset", Message: "A conexão caiu.", Cause: cause}
	withoutCause := &CallError{Outcome: CallRefused, Code: "http_client_error", Message: "O destino respondeu 404."}

	if withCause.Error() != "call http_reset: A conexão caiu.: connection reset" || !errors.Is(withCause, cause) {
		t.Fatalf("com causa: %q", withCause.Error())
	}
	if withoutCause.Error() != "call http_client_error: O destino respondeu 404." || withoutCause.Unwrap() != nil {
		t.Fatalf("sem causa: %q", withoutCause.Error())
	}
}

func TestActivityRefTaskNameJuntaNomeEVersao(t *testing.T) {
	if name := (ActivityRef{Name: "email.send", Version: 3}).TaskName(); name != "email.send.v3" {
		t.Fatalf("TaskName = %q", name)
	}
}
