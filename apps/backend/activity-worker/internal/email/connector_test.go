package email

import (
	"context"
	"errors"
	"net"
	"net/http"
	"strings"
	"testing"

	"github.com/aws/aws-sdk-go-v2/aws"
	awshttp "github.com/aws/aws-sdk-go-v2/aws/transport/http"
	"github.com/aws/aws-sdk-go-v2/service/sesv2"
	"github.com/aws/smithy-go"
	smithyhttp "github.com/aws/smithy-go/transport/http"

	"apps/backend/activity-worker/internal/core"
)

const platformSender = "no-reply@process-platform.local"

type fakeSender struct {
	inputs []*sesv2.SendEmailInput
	err    error
}

func (f *fakeSender) SendEmail(_ context.Context, input *sesv2.SendEmailInput, _ ...func(*sesv2.Options)) (*sesv2.SendEmailOutput, error) {
	f.inputs = append(f.inputs, input)
	if f.err != nil {
		return nil, f.err
	}
	return &sesv2.SendEmailOutput{MessageId: aws.String("msg-1")}, nil
}

func emailRequest(input map[string]any) core.Request {
	return core.Request{
		WorkspaceID:  "ws",
		RunID:        "run",
		ActivationID: "act",
		EffectKey:    "ws/run/act/1",
		Activity:     core.ActivityRef{Name: "email.send", Version: 1},
		Connection:   core.Connection{ID: "c2", Type: core.ConnectionEmail, Destination: "avisos@exemplo.com", Capacity: 5},
		Input:        input,
	}
}

func validInput() map[string]any {
	return map[string]any{"to": "ana@exemplo.com", "subject": "Pedido aprovado", "body": "Seu pedido foi aprovado."}
}

func requireCallError(t *testing.T, err error, outcome core.CallOutcome, code string) *core.CallError {
	t.Helper()
	var callErr *core.CallError
	if !errors.As(err, &callErr) {
		t.Fatalf("erro %v não é *core.CallError", err)
	}
	if callErr.Outcome != outcome || callErr.Code != code {
		t.Fatalf("falha %d %s, esperava %d %s", callErr.Outcome, callErr.Code, outcome, code)
	}
	return callErr
}

func TestExecuteEnviaPeloRemetenteDaPlataformaComRespostaParaAConexao(t *testing.T) {
	sender := &fakeSender{}

	result, err := New(sender, platformSender).Execute(context.Background(), emailRequest(validInput()))

	if err != nil {
		t.Fatalf("Execute: %v", err)
	}
	if result.Output["messageId"] != "msg-1" || result.Effect.Summary != summarySent {
		t.Fatalf("resultado %+v", result)
	}
	input := sender.inputs[0]
	simple := input.Content.Simple
	checks := map[string]string{
		"remetente":    aws.ToString(input.FromEmailAddress),
		"resposta":     strings.Join(input.ReplyToAddresses, ","),
		"destinatário": input.Destination.ToAddresses[0],
		"assunto":      aws.ToString(simple.Subject.Data),
		"mensagem":     aws.ToString(simple.Body.Text.Data),
		"codificação":  aws.ToString(simple.Body.Text.Charset),
	}
	want := map[string]string{
		"remetente":    platformSender,
		"resposta":     "avisos@exemplo.com",
		"destinatário": "ana@exemplo.com",
		"assunto":      "Pedido aprovado",
		"mensagem":     "Seu pedido foi aprovado.",
		"codificação":  "UTF-8",
	}
	for name, value := range want {
		if checks[name] != value {
			t.Errorf("%s = %q, esperava %q", name, checks[name], value)
		}
	}
}

func TestExecuteRecusaMensagemIncompleta(t *testing.T) {
	cases := map[string]func(request *core.Request){
		"sem destinatário":         func(request *core.Request) { delete(request.Input, "to") },
		"sem assunto":              func(request *core.Request) { request.Input["subject"] = "" },
		"sem mensagem":             func(request *core.Request) { request.Input["body"] = 7 },
		"sem endereço de resposta": func(request *core.Request) { request.Connection.Destination = "" },
	}
	for name, change := range cases {
		t.Run(name, func(t *testing.T) {
			sender := &fakeSender{}
			request := emailRequest(validInput())
			change(&request)

			_, err := New(sender, platformSender).Execute(context.Background(), request)

			requireCallError(t, err, core.CallRefused, codeInvalidInput)
			if len(sender.inputs) != 0 {
				t.Fatal("enviou a mensagem incompleta")
			}
		})
	}
}

func TestExecuteClassificaAFalhaDoSES(t *testing.T) {
	cases := []struct {
		name    string
		err     error
		outcome core.CallOutcome
		code    string
		message string
	}{
		{name: "limite de taxa não enviou", err: &smithy.GenericAPIError{Code: "TooManyRequestsException", Fault: smithy.FaultClient}, outcome: core.CallNotSent, code: codeThrottled},
		{name: "mensagem recusada", err: &smithy.GenericAPIError{Code: "MessageRejected", Fault: smithy.FaultClient}, outcome: core.CallRefused, code: codeRejected, message: "O SES recusou a mensagem."},
		{name: "remetente não verificado", err: &smithy.GenericAPIError{Code: "MailFromDomainNotVerifiedException", Fault: smithy.FaultClient}, outcome: core.CallRefused, code: codeRejected, message: "O remetente da plataforma não está verificado no SES."},
		{name: "outra recusa do lado de quem chama", err: &smithy.GenericAPIError{Code: "BadRequestException", Fault: smithy.FaultClient}, outcome: core.CallRefused, code: codeRejected, message: "O SES recusou o e-mail."},
		{name: "erro do SES pode ter enviado", err: &smithy.GenericAPIError{Code: "InternalFailure", Fault: smithy.FaultServer}, outcome: core.CallUnanswered, code: codeNoResponse},
		{name: "nome do SES não resolve", err: &net.DNSError{Err: "no such host", Name: "email.us-east-1.amazonaws.com"}, outcome: core.CallNotSent, code: codeUnreachable},
		{name: "conexão recusada", err: &net.OpError{Op: "dial", Err: errors.New("connection refused")}, outcome: core.CallNotSent, code: codeUnreachable},
		{name: "queda depois de enviar", err: &net.OpError{Op: "read", Err: errors.New("connection reset")}, outcome: core.CallUnanswered, code: codeNoResponse},
		{name: "prazo vencido", err: context.DeadlineExceeded, outcome: core.CallUnanswered, code: codeNoResponse},
	}
	for _, tc := range cases {
		t.Run(tc.name, func(t *testing.T) {
			_, err := New(&fakeSender{err: tc.err}, platformSender).Execute(context.Background(), emailRequest(validInput()))

			callErr := requireCallError(t, err, tc.outcome, tc.code)
			if tc.message != "" && callErr.Message != tc.message {
				t.Fatalf("mensagem %q, esperava %q", callErr.Message, tc.message)
			}
			requireCause(t, callErr, tc.err)
		})
	}
}

// requireCause confere a causa que vai para o log: o erro da API do SES vira
// só o código; os demais seguem embrulhados.
func requireCause(t *testing.T, callErr *core.CallError, original error) {
	t.Helper()
	var apiErr smithy.APIError
	if !errors.As(original, &apiErr) {
		if !errors.Is(callErr, original) {
			t.Fatalf("erro sem a causa: %v", callErr)
		}
		return
	}
	if callErr.Cause == nil || callErr.Cause.Error() != "ses "+apiErr.ErrorCode() {
		t.Fatalf("causa %v, esperava só o código %s", callErr.Cause, apiErr.ErrorCode())
	}
}

func TestExecuteLogaSoOCodigoEOIdDaRequisicaoDoSES(t *testing.T) {
	rejected := &smithy.OperationError{
		ServiceID:     "SESv2",
		OperationName: "SendEmail",
		Err: &awshttp.ResponseError{
			RequestID: "req-123",
			ResponseError: &smithyhttp.ResponseError{
				Response: &smithyhttp.Response{Response: &http.Response{StatusCode: http.StatusBadRequest}},
				Err: &smithy.GenericAPIError{
					Code:    "MessageRejected",
					Message: "Email address is not verified. The following identities failed the check in region US-EAST-1: no-reply@process-platform.local, ana@exemplo.com",
					Fault:   smithy.FaultClient,
				},
			},
		},
	}

	_, err := New(&fakeSender{err: rejected}, platformSender).Execute(context.Background(), emailRequest(validInput()))

	callErr := requireCallError(t, err, core.CallRefused, codeRejected)
	if callErr.Cause.Error() != "ses MessageRejected request req-123" {
		t.Fatalf("causa %q", callErr.Cause)
	}
	for _, address := range []string{"ana@exemplo.com", platformSender} {
		if strings.Contains(err.Error(), address) {
			t.Fatalf("o endereço %s foi para o erro: %v", address, err)
		}
	}
}

func TestExecuteConfereODominioDoDestinatario(t *testing.T) {
	cases := []struct {
		name    string
		to      string
		domains []string
		allowed bool
	}{
		{name: "lista vazia não restringe", to: "ana@qualquer.com", allowed: true},
		{name: "domínio da lista", to: "ana@exemplo.com", domains: []string{"parceiro.com", "exemplo.com"}, allowed: true},
		{name: "domínio sem diferenciar maiúsculas", to: "ana@Exemplo.COM", domains: []string{"exemplo.com"}, allowed: true},
		{name: "endereço com nome de exibição", to: "Ana <ana@exemplo.com>", domains: []string{"exemplo.com"}, allowed: true},
		{name: "domínio fora da lista", to: "ana@outro.com", domains: []string{"exemplo.com"}},
		{name: "subdomínio não listado", to: "ana@vendas.exemplo.com", domains: []string{"exemplo.com"}},
		{name: "mais de um endereço", to: "ana@exemplo.com, bia@outro.com", domains: []string{"exemplo.com"}},
		{name: "quebra de linha no endereço", to: "ana@exemplo.com\r\nBcc: bia@outro.com", domains: []string{"exemplo.com"}},
		{name: "texto que não é endereço", to: "ninguém", domains: []string{"exemplo.com"}},
	}
	for _, tc := range cases {
		t.Run(tc.name, func(t *testing.T) {
			sender := &fakeSender{}
			request := emailRequest(validInput())
			request.Input["to"] = tc.to
			request.Connection.AllowedRecipientDomains = tc.domains

			_, err := New(sender, platformSender).Execute(context.Background(), request)

			if tc.allowed {
				if err != nil || len(sender.inputs) != 1 {
					t.Fatalf("Execute: %v, envios %d", err, len(sender.inputs))
				}
				return
			}
			requireCallError(t, err, core.CallRefused, codeRecipientNotAllowed)
			if len(sender.inputs) != 0 {
				t.Fatal("enviou para destinatário fora dos domínios")
			}
		})
	}
}
