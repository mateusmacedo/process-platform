// Package email é o conector da atividade email.send: envia pelo SES v2, com o
// remetente fixo da plataforma e a resposta para o destino da conexão de
// e-mail do espaço (ADR 0044). No Floci, a mensagem aparece em GET /_aws/ses.
package email

import (
	"context"
	"errors"
	"fmt"
	"net"
	"net/mail"
	"strings"

	"github.com/aws/aws-sdk-go-v2/aws"
	"github.com/aws/aws-sdk-go-v2/service/sesv2"
	"github.com/aws/aws-sdk-go-v2/service/sesv2/types"
	"github.com/aws/smithy-go"

	"apps/backend/activity-worker/internal/core"
)

// Sender é o recorte do cliente do SES v2 que o conector usa. O cliente é
// criado sem retentativa própria: repetir um envio que saiu mandaria o e-mail
// duas vezes, e quem decide repetir é o núcleo.
type Sender interface {
	SendEmail(ctx context.Context, input *sesv2.SendEmailInput, options ...func(*sesv2.Options)) (*sesv2.SendEmailOutput, error)
}

const (
	codeInvalidInput        = "invalid_input"
	codeRecipientNotAllowed = "recipient_not_allowed"
	codeThrottled           = "email_throttled"
	codeRejected            = "email_rejected"
	codeUnreachable         = "email_unreachable"
	codeNoResponse          = "email_no_response"
	charset                 = "UTF-8"
	summarySent             = "E-mail enviado"
)

// Connector implementa core.ActivityHandler para email.send.
//
// WHY: o remetente é o da plataforma (SES_SENDER_ADDRESS), e não o da
// conexão: quem administra um espaço não escolhe com que identidade o SES
// assina; o destino da conexão vai no Reply-To.
type Connector struct {
	sender      Sender
	fromAddress string
}

func New(sender Sender, fromAddress string) *Connector {
	return &Connector{sender: sender, fromAddress: fromAddress}
}

type message struct {
	replyTo string
	to      string
	subject string
	body    string
}

// Execute envia o e-mail e devolve o messageId do SES.
func (c *Connector) Execute(ctx context.Context, request core.Request) (core.Result, error) {
	msg, err := parseMessage(request)
	if err != nil {
		return core.Result{}, err
	}
	output, err := c.sender.SendEmail(ctx, &sesv2.SendEmailInput{
		FromEmailAddress: aws.String(c.fromAddress),
		ReplyToAddresses: []string{msg.replyTo},
		Destination:      &types.Destination{ToAddresses: []string{msg.to}},
		Content: &types.EmailContent{Simple: &types.Message{
			Subject: &types.Content{Data: aws.String(msg.subject), Charset: aws.String(charset)},
			Body:    &types.Body{Text: &types.Content{Data: aws.String(msg.body), Charset: aws.String(charset)}},
		}},
	})
	if err != nil {
		return core.Result{}, classify(err)
	}
	return core.Result{
		Output: map[string]any{"messageId": aws.ToString(output.MessageId)},
		Effect: core.EffectSummary{Summary: summarySent},
	}, nil
}

func parseMessage(request core.Request) (message, error) {
	to, _ := request.Input["to"].(string)
	subject, _ := request.Input["subject"].(string)
	body, _ := request.Input["body"].(string)
	msg := message{replyTo: request.Connection.Destination, to: to, subject: subject, body: body}
	if msg.replyTo == "" {
		return message{}, refused(codeInvalidInput, "A conexão de e-mail está sem o endereço de resposta.", nil)
	}
	if msg.to == "" || msg.subject == "" || msg.body == "" {
		return message{}, refused(codeInvalidInput, "O e-mail precisa de destinatário, assunto e mensagem.", nil)
	}
	if !recipientAllowed(msg.to, request.Connection.AllowedRecipientDomains) {
		return message{}, refused(codeRecipientNotAllowed, "O destinatário está fora dos domínios permitidos na conexão de e-mail.", nil)
	}
	return msg, nil
}

// recipientAllowed confere o domínio do destinatário contra a lista da
// conexão; a lista vazia não restringe. O domínio casa inteiro, sem
// subdomínios, e o destinatário precisa ser um endereço só.
func recipientAllowed(to string, allowedDomains []string) bool {
	if len(allowedDomains) == 0 {
		return true
	}
	address, err := mail.ParseAddress(to)
	if err != nil {
		return false
	}
	_, domain, found := strings.Cut(address.Address, "@")
	if !found {
		return false
	}
	for _, allowed := range allowedDomains {
		if strings.EqualFold(domain, allowed) {
			return true
		}
	}
	return false
}

var throttlingCodes = map[string]bool{
	"TooManyRequestsException": true,
	"LimitExceededException":   true,
	"ThrottlingException":      true,
	"Throttling":               true,
}

var rejectionMessages = map[string]string{
	"MessageRejected":                    "O SES recusou a mensagem.",
	"MailFromDomainNotVerifiedException": "O remetente da plataforma não está verificado no SES.",
	"AccountSuspendedException":          "O envio de e-mail está suspenso na conta.",
	"SendingPausedException":             "O envio de e-mail está pausado na conta.",
}

// classify traduz a falha do SES pelo que se sabe do envio: limite de taxa e
// falta de conexão não enviaram nada; erro do lado de quem chama é recusa
// definitiva; o resto (erro do SES, prazo, queda) pode ter enviado.
func classify(err error) *core.CallError {
	var apiErr smithy.APIError
	if errors.As(err, &apiErr) {
		return classifyAPIError(apiErr, err)
	}
	if notConnected(err) {
		return notSent(codeUnreachable, "Não foi possível conectar ao SES.", err)
	}
	return unanswered(codeNoResponse, "O envio saiu e o SES não respondeu.", err)
}

func classifyAPIError(apiErr smithy.APIError, err error) *core.CallError {
	code := apiErr.ErrorCode()
	cause := apiCause(code, err)
	if throttlingCodes[code] {
		return notSent(codeThrottled, "O SES pediu para esperar antes de novo envio.", cause)
	}
	if apiErr.ErrorFault() == smithy.FaultClient {
		message, known := rejectionMessages[code]
		if !known {
			message = "O SES recusou o e-mail."
		}
		return refused(codeRejected, message, cause)
	}
	return unanswered(codeNoResponse, "O SES não confirmou o envio.", cause)
}

// apiCause é a causa que vai para o log: o código do erro do SES e o id da
// requisição, quando o SDK o traz.
//
// WHY: a mensagem do SES cita os endereços recusados (remetente e, na conta
// em sandbox, o destinatário), que não vão para o log.
func apiCause(code string, err error) error {
	var withRequestID interface{ ServiceRequestID() string }
	if errors.As(err, &withRequestID) && withRequestID.ServiceRequestID() != "" {
		return fmt.Errorf("ses %s request %s", code, withRequestID.ServiceRequestID())
	}
	return fmt.Errorf("ses %s", code)
}

func notConnected(err error) bool {
	var dnsErr *net.DNSError
	if errors.As(err, &dnsErr) {
		return true
	}
	var opErr *net.OpError
	return errors.As(err, &opErr) && opErr.Op == "dial"
}

func refused(code, message string, cause error) *core.CallError {
	return &core.CallError{Outcome: core.CallRefused, Code: code, Message: message, Cause: cause}
}

func notSent(code, message string, cause error) *core.CallError {
	return &core.CallError{Outcome: core.CallNotSent, Code: code, Message: message, Cause: cause}
}

func unanswered(code, message string, cause error) *core.CallError {
	return &core.CallError{Outcome: core.CallUnanswered, Code: code, Message: message, Cause: cause}
}
