package main

import (
	"context"
	"fmt"
	"log/slog"
	"net/http"
	"os"
	"time"

	"github.com/aws/aws-lambda-go/lambda"
	awsconfig "github.com/aws/aws-sdk-go-v2/config"
	"github.com/aws/aws-sdk-go-v2/service/secretsmanager"
	"github.com/awslabs/aws-lambda-go-api-proxy/httpadapter"

	"apps/backend/backoffice-bff/internal/access"
	"apps/backend/backoffice-bff/internal/core"
	"apps/backend/backoffice-bff/internal/oidc"
	"apps/backend/backoffice-bff/internal/relay"
)

// WHY: o mesmo router atende os dois runtimes; na Lambda, o adaptador converte
// o payload 2.0 do HTTP API em requisição net/http.
func main() {
	setupLogger()
	router, err := buildRouter(context.Background(), os.Getenv, secretsManager)
	if err != nil {
		slog.Error("startup_failed", "error", err)
		os.Exit(1)
	}
	if runningOnLambda() {
		lambda.Start(httpadapter.NewV2(router).ProxyWithContext)
		return
	}
	serve(router)
}

// NOTE: a configuração padrão do SDK respeita AWS_ENDPOINT_URL, que aponta
// para o Floci no ambiente local.
func secretsManager(ctx context.Context) (secretReader, error) {
	awsConfig, err := awsconfig.LoadDefaultConfig(ctx)
	if err != nil {
		return nil, fmt.Errorf("carregar a configuração da AWS: %w", err)
	}
	return secretsmanager.NewFromConfig(awsConfig), nil
}

// WHY: o provedor responde em milissegundos; o prazo curto mantém a requisição
// do painel bem abaixo dos 29 s da função quando ele está fora do ar.
const providerTimeout = 5 * time.Second

// WHY: o access é outra função; o prazo cobre a partida a frio dele e ainda
// fica bem abaixo dos 29 s desta. Passado o prazo, a sessão responde sem as
// permissões.
const accessTimeout = 10 * time.Second

// WHY: o board é outra função e consulta o access a cada comando; o prazo
// cobre a partida a frio dos dois juntos (cerca de 5,5 s medidos no Floci). O
// pior caminho desta função, chamar o board, renovar o token no provedor e
// chamar de novo, fica abaixo dos 29 s dela.
const boardTimeout = 10 * time.Second

// WHY: o process também é outra função e consulta o access a cada comando; o
// prazo é o do board, que já cobre a partida a frio dos dois juntos. O pior
// caminho desta função, chamar o process, renovar o token no provedor e chamar
// de novo, fica abaixo dos 29 s dela.
const processTimeout = 10 * time.Second

// WHY: o run e o task também são outras funções e consultam o access a cada
// comando; o prazo é o do board, que já cobre a partida a frio dos dois juntos.
// O pior caminho desta função, chamar o serviço, renovar o token no provedor e
// chamar de novo, fica abaixo dos 29 s dela.
const (
	runTimeout  = 10 * time.Second
	taskTimeout = 10 * time.Second
)

func buildRouter(
	ctx context.Context,
	getenv func(string) string,
	newSecretReader func(context.Context) (secretReader, error),
) (http.Handler, error) {
	settings, err := loadConfig(getenv)
	if err != nil {
		return nil, fmt.Errorf("configuração inválida: %w", err)
	}
	reader, err := newSecretReader(ctx)
	if err != nil {
		return nil, err
	}
	clientSecret, err := loadClientSecret(ctx, reader, settings.clientSecretARN)
	if err != nil {
		return nil, err
	}

	settings.oidc.ClientSecret = clientSecret
	provider := oidc.NewProvider(settings.oidc, &http.Client{Timeout: providerTimeout})
	protection, err := crossOriginProtection(settings.publicBaseURL)
	if err != nil {
		return nil, err
	}
	accessHTTP := forwardingRequestID(&http.Client{Timeout: accessTimeout})
	sessions := core.NewSessions(provider, access.NewClient(settings.accessBaseURL, accessHTTP))
	sessionCookies := cookies{secure: settings.secureCookies}
	handlers := authHandlers{
		sessions:      sessions,
		cookies:       sessionCookies,
		publicBaseURL: settings.publicBaseURL,
	}
	boardHTTP := forwardingRequestID(&http.Client{Timeout: boardTimeout})
	processHTTP := forwardingRequestID(&http.Client{Timeout: processTimeout})
	runHTTP := forwardingRequestID(&http.Client{Timeout: runTimeout})
	taskHTTP := forwardingRequestID(&http.Client{Timeout: taskTimeout})
	relays := []relayRoutes{
		accessRelay(sessions, sessionCookies, relay.NewClient(settings.accessBaseURL, accessHTTP, accessMaxReplyBytes)),
		boardRelay(sessions, sessionCookies, relay.NewClient(settings.boardBaseURL, boardHTTP, boardMaxReplyBytes)),
		processRelay(sessions, sessionCookies, relay.NewClient(settings.processBaseURL, processHTTP, processMaxReplyBytes)),
		runRelay(sessions, sessionCookies, relay.NewClient(settings.runBaseURL, runHTTP, runMaxReplyBytes)),
		taskRelay(sessions, sessionCookies, relay.NewClient(settings.taskBaseURL, taskHTTP, taskMaxReplyBytes)),
	}
	return newRouter(handlers, protection, relays...), nil
}
