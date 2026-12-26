package main

import (
	"encoding/json"
	"fmt"
	"os"
	"slices"
	"strconv"
	"strings"
	"testing"
)

const (
	contractPath  = "../../openapi/openapi.json"
	schemasPrefix = "#/components/schemas/"
)

// contract é o que o teste lê do OpenAPI: o esquema de cada resposta.
type contract struct {
	Paths      map[string]map[string]operation `json:"paths"`
	Components struct {
		Schemas map[string]schema `json:"schemas"`
	} `json:"components"`
}

type operation struct {
	Responses map[string]struct {
		Content map[string]struct {
			Schema schema `json:"schema"`
		} `json:"content"`
	} `json:"responses"`
}

type schema struct {
	Ref        string            `json:"$ref"`
	Type       string            `json:"type"`
	Required   []string          `json:"required"`
	Properties map[string]schema `json:"properties"`
	Items      *schema           `json:"items"`
	Enum       []string          `json:"enum"`
}

func readContract(t *testing.T) contract {
	t.Helper()
	content, err := os.ReadFile(contractPath)
	if err != nil {
		t.Fatalf("ler o contrato: %v", err)
	}
	var read contract
	if err := json.Unmarshal(content, &read); err != nil {
		t.Fatalf("contrato fora do JSON: %v", err)
	}
	return read
}

func (c contract) requireResponse(t *testing.T, path, method string, status int, body []byte) {
	t.Helper()
	response, declared := c.Paths[path][method].Responses[strconv.Itoa(status)]
	if !declared {
		t.Fatalf("%s %s não declara o estado %d", method, path, status)
	}
	var value any
	if err := json.Unmarshal(body, &value); err != nil {
		t.Fatalf("a resposta não é JSON: %v", err)
	}
	if problems := c.problems(response.Content["application/json"].Schema, value, "resposta"); len(problems) > 0 {
		t.Fatalf("a resposta não segue o contrato: %s", strings.Join(problems, "; "))
	}
}

func (c contract) problems(expected schema, value any, at string) []string {
	if name, isRef := strings.CutPrefix(expected.Ref, schemasPrefix); isRef {
		expected = c.Components.Schemas[name]
	}
	if typeOf(value) != expected.Type && (expected.Type != "integer" || typeOf(value) != "number") {
		return []string{fmt.Sprintf("%s é %s, esperava %q", at, typeOf(value), expected.Type)}
	}
	switch read := value.(type) {
	case map[string]any:
		return c.objectProblems(expected, read, at)
	case []any:
		var found []string
		for index, item := range read {
			found = append(found, c.problems(*expected.Items, item, fmt.Sprintf("%s[%d]", at, index))...)
		}
		return found
	case string:
		if len(expected.Enum) > 0 && !slices.Contains(expected.Enum, read) {
			return []string{at + " fora das opções"}
		}
	}
	return nil
}

func (c contract) objectProblems(expected schema, members map[string]any, at string) []string {
	var found []string
	for _, name := range expected.Required {
		if _, present := members[name]; !present {
			found = append(found, at+" sem "+name)
		}
	}
	for name, member := range members {
		property, declared := expected.Properties[name]
		if !declared {
			found = append(found, at+" com "+name+", que o contrato não tem")
			continue
		}
		found = append(found, c.problems(property, member, at+"."+name)...)
	}
	return found
}

func typeOf(value any) string {
	switch value.(type) {
	case map[string]any:
		return "object"
	case []any:
		return "array"
	case string:
		return "string"
	case float64:
		return "number"
	case bool:
		return "boolean"
	default:
		return "null"
	}
}
