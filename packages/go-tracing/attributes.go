// Package gotracing limpa o span na origem, antes do exportador: dele não sai
// endereço, query, identificador nem texto livre.
package gotracing

import (
	_ "embed"
	"encoding/json"
	"errors"
	"fmt"

	"go.opentelemetry.io/otel/attribute"
)

// NOTE: cópia da fonte única em packages/contracts/telemetry, feita pelo
// contracts:sync-go e ignorada pelo git.
//
//go:embed span-attributes.json
var attributesFile []byte

// WHY: lista ilegível derruba o processo na partida, antes de qualquer span.
var allowedKeys = mustReadKeys(attributesFile)

// Attributes é o número de chaves que um span pode levar.
func Attributes() int {
	return len(allowedKeys)
}

func mustReadKeys(content []byte) map[attribute.Key]bool {
	keys, err := readKeys(content)
	if err != nil {
		panic(fmt.Errorf("ler a lista de atributos de span: %w", err))
	}
	return keys
}

func readKeys(content []byte) (map[attribute.Key]bool, error) {
	var file struct {
		Attributes []attribute.Key `json:"attributes"`
	}
	if err := json.Unmarshal(content, &file); err != nil {
		return nil, err
	}
	if len(file.Attributes) == 0 {
		return nil, errors.New("lista vazia")
	}
	keys := make(map[attribute.Key]bool, len(file.Attributes))
	for _, key := range file.Attributes {
		keys[key] = true
	}
	return keys, nil
}
