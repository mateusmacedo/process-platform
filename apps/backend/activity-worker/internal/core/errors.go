package core

import (
	"fmt"
	"time"
)

// Kind diz como o motor trata a falha: transient repete com intervalo
// crescente (o efeito não aconteceu), failed não repete e abre o incidente
// activity-failed, e uncertain não repete e abre o incidente uncertain-effect
// (a chamada saiu e não se sabe se o efeito aconteceu).
type Kind string

const (
	KindTransient Kind = "transient"
	KindFailed    Kind = "failed"
	KindUncertain Kind = "uncertain"
)

// Códigos estáveis das falhas que o próprio núcleo decide; as da chamada levam
// o código do conector.
const (
	CodeInvalidRequest      = "invalid_request"
	CodeUnknownActivity     = "unknown_activity"
	CodeUnsupportedActivity = "unsupported_activity"
	CodeConnectionMismatch  = "connection_mismatch"
	CodeInvalidInput        = "invalid_input"
	CodeStoreUnavailable    = "store_unavailable"
	CodeNoSlot              = "no_slot"
	CodeRateLimited         = "rate_limited"
	CodeDeadlineExhausted   = "deadline_exhausted"
	CodeEffectUncertain     = "effect_uncertain"
	CodeCallUnanswered      = "call_unanswered"
	CodeInvalidOperation    = "operation_invalid"
)

// ActivityError é a falha de uma execução, já classificada. Message é segura
// para a tela (vai no detalhe do incidente); Cause fica só para o log.
// RetryAfter, na transitória, pede a próxima tentativa depois desse atraso em
// vez do intervalo da política; zero mantém o da política.
//
// NOTE: DeclaredCode é o código do erro que a operação declara. É texto que a
// pessoa edita: vai ao processo, e o log leva Code.
type ActivityError struct {
	Kind         Kind
	Code         string
	DeclaredCode string
	Message      string
	Fields       []FieldViolation
	Cause        error
	RetryAfter   time.Duration
}

func (e *ActivityError) Error() string {
	if e.Cause == nil {
		return fmt.Sprintf("%s %s: %s", e.Kind, e.Code, e.Message)
	}
	return fmt.Sprintf("%s %s: %s: %v", e.Kind, e.Code, e.Message, e.Cause)
}

func (e *ActivityError) Unwrap() error {
	return e.Cause
}

func transient(code, message string, cause error) *ActivityError {
	return &ActivityError{Kind: KindTransient, Code: code, Message: message, Cause: cause}
}

func failed(code, message string, cause error) *ActivityError {
	return &ActivityError{Kind: KindFailed, Code: code, Message: message, Cause: cause}
}

func uncertain(code, message string, cause error) *ActivityError {
	return &ActivityError{Kind: KindUncertain, Code: code, Message: message, Cause: cause}
}

// CallOutcome é o que se sabe do efeito quando a chamada do conector falha:
// CallNotSent, a chamada não saiu (DNS, conexão recusada) e repetir é seguro;
// CallRefused, o destino recusou de forma definitiva (resposta 4xx, destino
// bloqueado) e repetir não resolve; CallUnanswered, a chamada saiu e não houve
// resposta definitiva (5xx, prazo vencido, queda da conexão).
type CallOutcome int

const (
	CallNotSent CallOutcome = iota + 1
	CallRefused
	CallUnanswered
)

// CallError é a falha que o conector devolve; o núcleo a classifica pela
// repetição segura da atividade e da conexão. Message é segura para a tela.
// DeclaredCode e Fields só vêm na atividade guiada por operação: o código do
// erro que ela declara e os campos da resposta fora do contrato.
type CallError struct {
	Outcome      CallOutcome
	Code         string
	DeclaredCode string
	Message      string
	Fields       []FieldViolation
	Cause        error
}

func (e *CallError) Error() string {
	if e.Cause == nil {
		return fmt.Sprintf("call %s: %s", e.Code, e.Message)
	}
	return fmt.Sprintf("call %s: %s: %v", e.Code, e.Message, e.Cause)
}

func (e *CallError) Unwrap() error {
	return e.Cause
}
