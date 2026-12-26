// Package core concentra as regras do activity-worker (ADR 0044), sem
// dependência de runtime: o catálogo, o pedido de execução, o registro de
// efeito, as vagas por conexão e a classificação das falhas.
package core

import (
	"fmt"
	"time"
)

// Category diz o que a atividade faz: request pede algo a um sistema e
// message manda uma mensagem.
type Category string

const (
	CategoryRequest Category = "request"
	CategoryMessage Category = "message"
)

// ConnectionType é o tipo de conexão que uma atividade aceita.
type ConnectionType string

const (
	ConnectionHTTP  ConnectionType = "http"
	ConnectionEmail ConnectionType = "email"
)

// ActivityRef identifica uma versão do catálogo; a versão é imutável.
type ActivityRef struct {
	Name    string `json:"name"`
	Version int    `json:"version"`
}

// TaskName é o nome da atividade no Temporal, como http.request.v1.
func (r ActivityRef) TaskName() string {
	return fmt.Sprintf("%s.v%d", r.Name, r.Version)
}

// FieldViolation é um campo da entrada que o esquema da atividade recusa.
type FieldViolation struct {
	Name    string `json:"name"`
	Message string `json:"message"`
}

// InputValidator confere a entrada contra o esquema de entrada da atividade.
type InputValidator interface {
	Validate(input map[string]any) []FieldViolation
}

// ActivityType é uma entrada do catálogo, no que o worker usa para executar.
// ByOperation diz que a entrada, a saída e os erros vêm da operação do pedido,
// e não do catálogo.
type ActivityType struct {
	Ref            ActivityRef
	Title          string
	Category       Category
	ConnectionType ConnectionType
	Profile        string
	SafeToRepeat   bool
	ByOperation    bool
	Timeout        time.Duration
	Heartbeat      time.Duration
	Input          InputValidator
}

// Catalog é o catálogo de atividades embutido no worker.
type Catalog interface {
	Find(ref ActivityRef) (ActivityType, bool)
	Refs() []ActivityRef
}
