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
	"github.com/aws/aws-sdk-go-v2/service/cognitoidentityprovider"
	"github.com/aws/aws-sdk-go-v2/service/secretsmanager"
	"github.com/awslabs/aws-lambda-go-api-proxy/httpadapter"

	"apps/backend/backoffice-bff/internal/access"
	"apps/backend/backoffice-bff/internal/changes"
	"apps/backend/backoffice-bff/internal/cognito"
	"apps/backend/backoffice-bff/internal/core"
	"apps/backend/backoffice-bff/internal/oidc"
	"apps/backend/backoffice-bff/internal/relay"
)

// WHY: o mesmo router atende os dois runtimes; na Lambda, o adaptador converte
// o payload 2.0 do HTTP API em requisição net/http.
func main() {
	setupLogger()
	router, stopTracing, err := buildRouter(context.Background(), os.Getenv, awsClients)
	if err != nil {
		slog.Error("startup_failed", "error", err)
		os.Exit(1)
	}
	if runningOnLambda() {
		lambda.Start(httpadapter.NewV2(router).ProxyWithContext)
		return
	}
	serve(router, stopTracing)
}

// awsServices são os serviços da AWS que o BFF chama.
type awsServices struct {
	secrets  secretReader
	identity *cognitoidentityprovider.Client
}

// NOTE: a configuração padrão do SDK respeita AWS_ENDPOINT_URL, que aponta
// para o Floci no ambiente local.
func awsClients(ctx context.Context, traces *tracing) (awsServices, error) {
	awsConfig, err := awsconfig.LoadDefaultConfig(ctx)
	if err != nil {
		return awsServices{}, fmt.Errorf("carregar a configuração da AWS: %w", err)
	}
	traces.traceAWSCalls(&awsConfig)
	return awsServices{
		secrets:  secretsmanager.NewFromConfig(awsConfig),
		identity: cognitoidentityprovider.NewFromConfig(awsConfig),
	}, nil
}

// WHY: o provedor responde em milissegundos; o prazo curto mantém a requisição
// do painel bem abaixo dos 29 s da função quando ele está fora do ar.
const providerTimeout = 5 * time.Second

// WHY: o access é outra função; o prazo cobre a partida a frio dele e ainda
// fica bem abaixo dos 29 s desta. Passado o prazo, a sessão responde 502
// authorization_unavailable.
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
	runTimeout         = 10 * time.Second
	taskTimeout        = 10 * time.Second
	integrationTimeout = 10 * time.Second
)

// WHY: o assistance também é outra função e consulta o access e o serviço dono
// do que lê; o prazo é o do board. A partida a frio dos três ainda não foi
// medida.
const assistanceTimeout = 10 * time.Second

// WHY: o canal de tempo real consulta os donos a cada ciclo de 2 s; uma
// consulta que passasse do ciclo atrasaria os avisos de todos os recursos da
// conexão. A partida a frio de um dono derruba algumas consultas, e o canal
// tolera falhas seguidas antes de encerrar (ADR 0045).
const changesQueryTimeout = 1500 * time.Millisecond

func buildRouter(
	ctx context.Context,
	getenv func(string) string,
	newAWSServices func(context.Context, *tracing) (awsServices, error),
) (http.Handler, func(context.Context) error, error) {
	settings, err := loadConfig(getenv)
	if err != nil {
		return nil, nil, fmt.Errorf("configuração inválida: %w", err)
	}
	traces, err := startTracing(ctx, settings.tracesEndpoint)
	if err != nil {
		return nil, nil, err
	}
	services, err := newAWSServices(ctx, traces)
	if err != nil {
		return nil, nil, err
	}
	clientSecret, err := loadClientSecret(ctx, services.secrets, settings.clientSecretARN)
	if err != nil {
		return nil, nil, err
	}

	settings.clientSecret = clientSecret
	identity := oidc.NewProvider(settings.oidc, &http.Client{Timeout: providerTimeout})
	provider := cognitoProvider(settings, services.identity)
	protection, err := crossOriginProtection(settings.publicBaseURL)
	if err != nil {
		return nil, nil, err
	}
	serviceClient := func(timeout time.Duration) *http.Client {
		return traces.client(forwardingRequestID(&http.Client{Timeout: timeout}))
	}
	accessHTTP := askingAgain("access", serviceClient(accessTimeout))
	sessions := core.NewSessions(provider, identity, access.NewClient(settings.accessBaseURL, accessHTTP))
	sessionCookies := cookies{secure: settings.secureCookies}
	handlers := authHandlers{sessions: sessions, cookies: sessionCookies}
	boardHTTP := serviceClient(boardTimeout)
	processHTTP := serviceClient(processTimeout)
	runHTTP := serviceClient(runTimeout)
	taskHTTP := serviceClient(taskTimeout)
	integrationHTTP := serviceClient(integrationTimeout)
	assistanceHTTP := serviceClient(assistanceTimeout)
	changesHTTP := serviceClient(changesQueryTimeout)
	metrics := newMetricsWriter(os.Stdout, metricsService)
	groups := []routeGroup{
		signInRoutes{access: accountAccess(settings, provider), cookies: sessionCookies},
		accessRelay(sessions, sessionCookies, relay.NewClient(settings.accessBaseURL, accessHTTP, accessMaxReplyBytes)),
		boardRelay(sessions, sessionCookies, relay.NewClient(settings.boardBaseURL, boardHTTP, boardMaxReplyBytes)),
		processRelay(sessions, sessionCookies, relay.NewClient(settings.processBaseURL, processHTTP, processMaxReplyBytes)),
		runRelay(sessions, sessionCookies, relay.NewClient(settings.runBaseURL, runHTTP, runMaxReplyBytes)),
		taskRelay(sessions, sessionCookies, relay.NewClient(settings.taskBaseURL, taskHTTP, taskMaxReplyBytes)),
		integrationRelay(sessions, sessionCookies, relay.NewClient(settings.integrationBaseURL, integrationHTTP, integrationMaxReplyBytes)),
		assistanceRelay(sessions, sessionCookies, relay.NewClient(settings.assistanceBaseURL, assistanceHTTP, assistanceMaxReplyBytes)),
		realtimeChannel(sessions, sessionCookies, changeLogs(settings, changesHTTP), metrics),
		clientEventReports(sessions, sessionCookies, metrics),
	}
	router := measureRefusals(newRouter(handlers, protection, groups...), metrics)
	return traces.handler(router), traces.shutdown, nil
}

// cognitoProvider monta o adaptador com o app client do painel, já com o
// segredo dele.
func cognitoProvider(settings config, identity *cognitoidentityprovider.Client) *cognito.Provider {
	return cognito.NewProvider(identity, cognito.Config{
		UserPoolID:   settings.signIn.userPoolID,
		ClientID:     settings.oidc.ClientID,
		ClientSecret: settings.clientSecret,
		Timeout:      providerTimeout,
	})
}

func accountAccess(settings config, passwords core.PasswordProvider) *core.AccountAccess {
	return core.NewAccountAccess(passwords, settings.signIn.emailDomain, settings.signIn.passwordRule)
}

// changeLogs liga cada dono do registro de mudanças ao endereço do serviço
// dele, o mesmo das rotas repassadas.
func changeLogs(settings config, client *http.Client) map[core.ChangeOwner]core.ChangeLog {
	return map[core.ChangeOwner]core.ChangeLog{
		core.OwnerBoard: changes.NewClient(settings.boardBaseURL, client),
		core.OwnerRun:   changes.NewClient(settings.runBaseURL, client),
		core.OwnerTask:  changes.NewClient(settings.taskBaseURL, client),

		core.OwnerAssistance: changes.NewClient(settings.assistanceBaseURL, client),
	}
}
