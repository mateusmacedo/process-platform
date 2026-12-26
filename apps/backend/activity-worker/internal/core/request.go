package core

import (
	"errors"
	"fmt"
	"strconv"
	"strings"
)

// Connection é a conexão do espaço que a atividade usa, como o interpretador a
// leu no process. O valor do segredo nunca vem aqui: o conector o lê no
// Secrets Manager pelo id da conexão. RatePerMinute ausente (0) vale o padrão;
// AllowedRecipientDomains vazia não restringe o destinatário do e-mail.
type Connection struct {
	ID                      string         `json:"id"`
	Type                    ConnectionType `json:"type"`
	Destination             string         `json:"destination"`
	Capacity                int            `json:"capacity"`
	RatePerMinute           int            `json:"ratePerMinute,omitempty"`
	IdempotencyHeader       string         `json:"idempotencyHeader,omitempty"`
	AuthHeader              string         `json:"authHeader,omitempty"`
	SecretConfigured        bool           `json:"secretConfigured"`
	AllowedRecipientDomains []string       `json:"allowedRecipientDomains,omitempty"`
}

// CallsPerMinute é o limite de chamadas por minuto da conexão.
func (c Connection) CallsPerMinute() int {
	if c.RatePerMinute == 0 {
		return defaultRatePerMinute
	}
	return c.RatePerMinute
}

// Origin registra a pessoa ou o evento que deu origem à execução.
type Origin struct {
	PersonID string `json:"personId,omitempty"`
}

// Request é o pedido de execução de uma atividade, como o interpretador do
// run-worker o agenda na fila activity-standard. Operation só vem na atividade
// guiada por uma operação de contrato.
type Request struct {
	WorkspaceID  string         `json:"workspaceId"`
	RunID        string         `json:"runId"`
	ActivationID string         `json:"activationId"`
	EffectKey    string         `json:"effectKey"`
	Activity     ActivityRef    `json:"activity"`
	Connection   Connection     `json:"connection"`
	Input        map[string]any `json:"input"`
	Origin       Origin         `json:"origin"`
	Operation    *Operation     `json:"operation,omitempty"`
}

// EffectSummary resume o efeito para a linha do tempo, como "HTTP 201".
type EffectSummary struct {
	Summary string `json:"summary"`
}

// Result é a saída da atividade: os campos do esquema de saída e o resumo do
// efeito.
type Result struct {
	Output map[string]any `json:"output"`
	Effect EffectSummary  `json:"effect"`
}

const (
	minCapacity = 1
	maxCapacity = 100
)

const (
	defaultRatePerMinute = 60
	minRatePerMinute     = 1
	maxRatePerMinute     = 600
)

type requiredField struct {
	name  string
	value string
}

// checkRequest confere o formato do pedido; o conteúdo da entrada é do
// esquema da atividade.
func checkRequest(request Request) error {
	fields := []requiredField{
		{name: "workspaceId", value: request.WorkspaceID},
		{name: "runId", value: request.RunID},
		{name: "activationId", value: request.ActivationID},
		{name: "activity.name", value: request.Activity.Name},
		{name: "connection.id", value: request.Connection.ID},
	}
	var problems []error
	for _, field := range fields {
		if strings.TrimSpace(field.value) == "" {
			problems = append(problems, fmt.Errorf("%s vazio", field.name))
		}
	}
	if request.Activity.Version < 1 {
		problems = append(problems, fmt.Errorf("activity.version %d menor que 1", request.Activity.Version))
	}
	if request.Connection.Capacity < minCapacity || request.Connection.Capacity > maxCapacity {
		problems = append(problems, fmt.Errorf("connection.capacity %d fora de %d a %d", request.Connection.Capacity, minCapacity, maxCapacity))
	}
	if rate := request.Connection.CallsPerMinute(); rate < minRatePerMinute || rate > maxRatePerMinute {
		problems = append(problems, fmt.Errorf("connection.ratePerMinute %d fora de %d a %d", rate, minRatePerMinute, maxRatePerMinute))
	}
	if err := checkEffectKey(request); err != nil {
		problems = append(problems, err)
	}
	return errors.Join(problems...)
}

// checkEffectKey exige a chave <workspaceId>/<runId>/<activationId>/<n>, com n
// a partir de 1, para o efeito de uma etapa nunca colidir com o de outra.
func checkEffectKey(request Request) error {
	prefix := request.WorkspaceID + "/" + request.RunID + "/" + request.ActivationID + "/"
	suffix, found := strings.CutPrefix(request.EffectKey, prefix)
	if !found {
		return fmt.Errorf("effectKey %q fora do formato workspaceId/runId/activationId/n", request.EffectKey)
	}
	attempt, err := strconv.Atoi(suffix)
	if err != nil || attempt < 1 {
		return fmt.Errorf("effectKey %q sem o número da resolução a partir de 1", request.EffectKey)
	}
	return nil
}
