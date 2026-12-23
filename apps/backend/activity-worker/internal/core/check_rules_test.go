package core

import (
	"encoding/json"
	"os"
	"strings"
	"testing"
)

type conformanceCases struct {
	Paths []struct {
		Path  string `json:"path"`
		Valid bool   `json:"valid"`
	} `json:"paths"`
	Requests []struct {
		Path   string  `json:"path"`
		Value  string  `json:"value"`
		Target *string `json:"target"`
	} `json:"requests"`
}

func loadConformance(t *testing.T) conformanceCases {
	t.Helper()
	content, err := os.ReadFile("../../../../../packages/contracts/conformance/field-check-cases.json")
	if err != nil {
		t.Fatalf("ler os casos: %v", err)
	}
	var cases conformanceCases
	if err := json.Unmarshal(content, &cases); err != nil {
		t.Fatalf("casos inválidos: %v", err)
	}
	if len(cases.Paths) == 0 || len(cases.Requests) == 0 {
		t.Fatal("os casos vieram vazios")
	}
	return cases
}

func TestValidCheckPathSegueAConformidade(t *testing.T) {
	for _, c := range loadConformance(t).Paths {
		if got := ValidCheckPath(c.Path); got != c.Valid {
			t.Errorf("ValidCheckPath(%q) = %v, quero %v", c.Path, got, c.Valid)
		}
	}
}

func TestFillCheckPathSegueAConformidade(t *testing.T) {
	for _, c := range loadConformance(t).Requests {
		target, ok := FillCheckPath(c.Path, c.Value)
		if c.Target == nil {
			if ok {
				t.Errorf("FillCheckPath(%q, %q) aceitou: %q", c.Path, c.Value, target)
			}
			continue
		}
		if !ok || target != *c.Target {
			t.Errorf("FillCheckPath(%q, %q) = %q, %v; quero %q", c.Path, c.Value, target, ok, *c.Target)
		}
	}
}

func TestValidCheckPathRecusaCaminhoLongo(t *testing.T) {
	if ValidCheckPath("/" + strings.Repeat("a", 200) + "/{valor}") {
		t.Fatal("caminho com mais de 200 caracteres passou")
	}
}

func TestFillCheckPathRecusaValorQueViraHost(t *testing.T) {
	if _, ok := FillCheckPath("/{valor}", "/outro.example.com"); ok {
		t.Fatal("valor com barra no primeiro segmento passou")
	}
}
