//go:build integration

package email

import (
	"context"
	"crypto/rand"
	"encoding/json"
	"errors"
	"net/http"
	"strings"
	"testing"
	"time"

	"github.com/aws/aws-sdk-go-v2/aws"
	awsconfig "github.com/aws/aws-sdk-go-v2/config"
	"github.com/aws/aws-sdk-go-v2/credentials"
	"github.com/aws/aws-sdk-go-v2/service/sesv2"
	"github.com/aws/aws-sdk-go-v2/service/sesv2/types"
)

// flociEndpoint é o único ambiente AWS dos testes de integração; as
// credenciais são as fictícias do Floci.
const flociEndpoint = "http://localhost:4566"

type mailbox struct {
	Messages []struct {
		ID               string   `json:"Id"`
		Source           string   `json:"Source"`
		ReplyToAddresses []string `json:"ReplyToAddresses"`
		Subject          string   `json:"Subject"`
		Destination      struct {
			ToAddresses []string `json:"ToAddresses"`
		} `json:"Destination"`
	} `json:"messages"`
}

func flociSES(t *testing.T) *sesv2.Client {
	t.Helper()
	awsConfig, err := awsconfig.LoadDefaultConfig(context.Background(),
		awsconfig.WithRegion("us-east-1"),
		awsconfig.WithCredentialsProvider(credentials.NewStaticCredentialsProvider("test", "test", "")),
		awsconfig.WithBaseEndpoint(flociEndpoint),
	)
	if err != nil {
		t.Fatalf("configuração da AWS: %v", err)
	}
	return sesv2.NewFromConfig(awsConfig, func(options *sesv2.Options) { options.RetryMaxAttempts = 1 })
}

// verifySender cria a identidade do remetente, que o SES exige verificada, e
// a apaga no fim do teste.
func verifySender(t *testing.T, client *sesv2.Client, sender string) {
	t.Helper()
	_, err := client.CreateEmailIdentity(context.Background(), &sesv2.CreateEmailIdentityInput{EmailIdentity: aws.String(sender)})
	var exists *types.AlreadyExistsException
	if err != nil && !errors.As(err, &exists) {
		t.Fatalf("verificar o remetente: %v", err)
	}
	t.Cleanup(func() {
		if _, err := client.DeleteEmailIdentity(context.Background(), &sesv2.DeleteEmailIdentityInput{EmailIdentity: aws.String(sender)}); err != nil {
			t.Errorf("apagar a identidade do remetente: %v", err)
		}
	})
}

func readMailbox(t *testing.T) mailbox {
	t.Helper()
	ctx, cancel := context.WithTimeout(context.Background(), 10*time.Second)
	defer cancel()
	request, err := http.NewRequestWithContext(ctx, http.MethodGet, flociEndpoint+"/_aws/ses", nil)
	if err != nil {
		t.Fatalf("pedido da caixa: %v", err)
	}
	response, err := http.DefaultClient.Do(request)
	if err != nil {
		t.Fatalf("ler a caixa do SES: %v", err)
	}
	defer response.Body.Close()
	var box mailbox
	if err := json.NewDecoder(response.Body).Decode(&box); err != nil {
		t.Fatalf("caixa do SES: %v", err)
	}
	return box
}

func TestExecuteEnviaPeloSESDoFloci(t *testing.T) {
	client := flociSES(t)
	token := strings.ToLower(rand.Text()[:10])
	sender := "no-reply-" + token + "@process-platform.local"
	replyTo := "avisos-" + token + "@exemplo.com"
	verifySender(t, client, sender)
	request := emailRequest(map[string]any{"to": "destino-" + token + "@exemplo.com", "subject": "Teste " + token, "body": "Mensagem de teste."})
	request.Connection.Destination = replyTo

	result, err := New(client, sender).Execute(context.Background(), request)

	if err != nil {
		t.Fatalf("Execute: %v", err)
	}
	messageID, _ := result.Output["messageId"].(string)
	if messageID == "" {
		t.Fatalf("resultado sem messageId: %+v", result)
	}
	for _, message := range readMailbox(t).Messages {
		if message.ID != messageID {
			continue
		}
		replied := len(message.ReplyToAddresses) == 1 && message.ReplyToAddresses[0] == replyTo
		if message.Source != sender || !replied || message.Subject != "Teste "+token || message.Destination.ToAddresses[0] != "destino-"+token+"@exemplo.com" {
			t.Fatalf("mensagem na caixa %+v", message)
		}
		return
	}
	t.Fatalf("mensagem %s fora da caixa do SES do Floci", messageID)
}
