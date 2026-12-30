package main

import (
	"context"
	"crypto/hkdf"
	"crypto/rand"
	"crypto/sha256"
	"encoding/json"
	"errors"
	"fmt"
	"io"
	"log/slog"
	"net/http"
	"strings"
	"time"

	"github.com/aws/aws-lambda-go/lambda"
	awsconfig "github.com/aws/aws-sdk-go-v2/config"
	"github.com/aws/aws-sdk-go-v2/service/dynamodb"
	"github.com/aws/aws-sdk-go-v2/service/secretsmanager"
	"github.com/awslabs/aws-lambda-go-api-proxy/httpadapter"

	"apps/backend/activity-worker/internal/core"
	"apps/backend/activity-worker/internal/dynamo"
	"apps/backend/activity-worker/internal/httpcall"
	"apps/backend/activity-worker/internal/machineauth"
	"apps/backend/activity-worker/internal/outbound"
	"apps/backend/activity-worker/internal/process"
	"apps/backend/activity-worker/internal/secrets"
)

// startLambda entrega o handler ao runtime da Lambda; o teste troca.
var startLambda = lambda.Start

const secretTimeout = 3 * time.Second

const (
	digestKeyPurpose = "activity-worker/field-check-cache"
	digestKeyBytes   = 32
)

// runFunction monta a conferência e a entrega ao runtime da Lambda.
func runFunction(ctx context.Context, lookup lookupFunc, stdout io.Writer) int {
	cfg, err := loadCheckConfig(lookup)
	if err != nil {
		newLogger(stdout, slog.LevelInfo).Error("config_invalid", "error", err)
		return exitError
	}
	logger := newLogger(stdout, cfg.logLevel)
	traces, err := startTracing(ctx, cfg.otlpEndpoint, logger)
	if err != nil {
		logger.Error("worker_failed", "error", err)
		return exitError
	}
	observers := checkObservers{logger: logger, metrics: newMetricsWriter(stdout, metricsService), traces: traces}
	router, err := buildCheckRouter(ctx, cfg, observers)
	if err != nil {
		logger.Error("worker_failed", "error", err)
		return exitError
	}
	startLambda(httpadapter.NewV2(router).ProxyWithContext)
	return exitOK
}

type checkObservers struct {
	logger  *slog.Logger
	metrics *metricsWriter
	traces  *tracing
}

// buildCheckRouter monta a conferência com os clientes de verdade.
//
// WHY: a chave do cache sai do segredo do client de máquina, já lido aqui;
// trocar o segredo só esvazia o cache, que dura cinco minutos.
func buildCheckRouter(ctx context.Context, cfg checkConfig, observers checkObservers) (http.Handler, error) {
	awsCfg, err := awsconfig.LoadDefaultConfig(ctx)
	if err != nil {
		return nil, fmt.Errorf("carregar a configuração da AWS: %w", err)
	}
	observers.traces.traceAWSCalls(&awsCfg)
	secretsClient := secretsmanager.NewFromConfig(awsCfg)
	clientSecret, err := loadClientSecret(ctx, secretsClient, cfg.clientSecretARN)
	if err != nil {
		return nil, err
	}
	tableClient := dynamodb.NewFromConfig(awsCfg)
	digestKey, err := hkdf.Key(sha256.New, []byte(clientSecret), nil, digestKeyPurpose, digestKeyBytes)
	if err != nil {
		return nil, fmt.Errorf("derivar a chave do cache: %w", err)
	}
	table := dynamo.NewChecks(tableClient, cfg.tableName, digestKey)
	checker, err := core.NewChecker(core.CheckerDeps{
		Connections: process.New(process.Config{
			BaseURL:      cfg.processBaseURL,
			TokenURL:     strings.TrimSuffix(cfg.oauthBaseURL, "/") + "/oauth2/token",
			ClientID:     cfg.clientID,
			ClientSecret: clientSecret,
			Transport:    observers.traces.serviceTransport(),
		}),
		Caller:      httpcall.New(outbound.New(secrets.NewReader(secretsClient, cfg.secretPrefix), outbound.Options{PrivateAllowlist: cfg.privateAllowlist})),
		People:      table,
		Cache:       table,
		Slots:       dynamo.NewSlots(tableClient, cfg.tableName),
		Rates:       dynamo.NewRates(tableClient, cfg.tableName),
		Clock:       systemClock{},
		NewHolderID: rand.Text,
	})
	if err != nil {
		return nil, fmt.Errorf("montar a conferência: %w", err)
	}
	verifier := machineauth.New(machineauth.Config{
		Issuer:       cfg.issuer,
		JWKSURL:      strings.TrimSuffix(cfg.oidcURL, "/") + "/.well-known/jwks.json",
		TaskClientID: cfg.taskClientID,
		RunClientID:  cfg.runClientID,
	})
	router := newCheckRouter(checkHandler{
		verifier: verifier,
		checker:  checker,
		batches:  checker,
		metrics:  observers.metrics,
		logger:   observers.logger,
	})
	return observers.traces.handler(router), nil
}

// WHY: o segredo do client de máquina fica no Secrets Manager e só o ARN vem
// pelo ambiente (ADR 0004); o erro do json pode citar um trecho dele, e por
// isso não é embrulhado.
func loadClientSecret(ctx context.Context, client secrets.Client, arn string) (string, error) {
	ctx, cancel := context.WithTimeout(ctx, secretTimeout)
	defer cancel()
	output, err := client.GetSecretValue(ctx, &secretsmanager.GetSecretValueInput{SecretId: &arn})
	if err != nil {
		return "", fmt.Errorf("ler o segredo do client de máquina: %w", err)
	}
	var credentials struct {
		ClientSecret string `json:"client_secret"`
	}
	if output.SecretString == nil || json.Unmarshal([]byte(*output.SecretString), &credentials) != nil || credentials.ClientSecret == "" {
		return "", errors.New("o segredo do client de máquina não tem client_secret")
	}
	return credentials.ClientSecret, nil
}
