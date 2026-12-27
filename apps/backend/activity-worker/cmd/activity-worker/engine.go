package main

import (
	"context"
	"crypto/rand"
	"fmt"
	"log/slog"
	"time"

	awsconfig "github.com/aws/aws-sdk-go-v2/config"
	"github.com/aws/aws-sdk-go-v2/service/dynamodb"
	"github.com/aws/aws-sdk-go-v2/service/secretsmanager"
	"github.com/aws/aws-sdk-go-v2/service/sesv2"
	"go.temporal.io/sdk/client"
	temporallog "go.temporal.io/sdk/log"
	"go.temporal.io/sdk/worker"

	"apps/backend/activity-worker/internal/catalog"
	"apps/backend/activity-worker/internal/core"
	"apps/backend/activity-worker/internal/dynamo"
	"apps/backend/activity-worker/internal/email"
	"apps/backend/activity-worker/internal/httpcall"
	"apps/backend/activity-worker/internal/outbound"
	"apps/backend/activity-worker/internal/secrets"
	"apps/backend/activity-worker/internal/soapcall"
)

// taskQueue é a fila do perfil standard (ADR 0044); perfil novo vira fila nova.
const (
	taskQueue       = "activity-standard"
	standardProfile = "standard"
)

// WHY: limite explícito de atividades simultâneas por réplica, como
// backpressure; as vagas por conexão limitam cada destino, e este número
// limita a réplica.
const maxConcurrentActivities = 50

// WHY: o Stop espera as atividades em curso até este prazo; somado ao
// fechamento do health, cabe nos 30 s entre o SIGTERM e o SIGKILL.
const workerStopTimeout = 20 * time.Second

const temporalDialTimeout = 10 * time.Second

var (
	httpRequestV1 = core.ActivityRef{Name: "http.request", Version: 1}
	emailSendV1   = core.ActivityRef{Name: "email.send", Version: 1}

	httpOperationV1 = core.ActivityRef{Name: "http.operation", Version: 1}
	soapCallV1      = core.ActivityRef{Name: "soap.call", Version: 1}
)

// engineWorker é o worker do Temporal, no que o laço de vida usa.
type engineWorker interface {
	Start() error
	Stop()
}

// awsClients são os clientes do SDK, criados uma vez na partida.
//
// NOTE: a configuração padrão do SDK respeita AWS_ENDPOINT_URL (o Floci, no
// ambiente local) e AWS_REGION.
type awsClients struct {
	dynamo  *dynamodb.Client
	secrets *secretsmanager.Client
	ses     *sesv2.Client
}

func newAWSClients(ctx context.Context, traces *tracing) (awsClients, error) {
	awsConfig, err := awsconfig.LoadDefaultConfig(ctx)
	if err != nil {
		return awsClients{}, fmt.Errorf("carregar a configuração da AWS: %w", err)
	}
	traces.traceAWSCalls(&awsConfig)
	return awsClients{
		dynamo:  dynamodb.NewFromConfig(awsConfig),
		secrets: secretsmanager.NewFromConfig(awsConfig),
		ses:     sesv2.NewFromConfig(awsConfig, withoutRetry),
	}, nil
}

// WHY: repetir um envio que saiu mandaria o e-mail duas vezes; quem decide
// repetir é o núcleo, pelo que se sabe do efeito, e o Temporal.
func withoutRetry(options *sesv2.Options) {
	options.RetryMaxAttempts = 1
}

// connectors liga cada versão do catálogo ao conector que a executa, medido
// pelo tipo de conexão que ele atende. A ligação é por versão: uma versão nova
// sem conector faz o NewRunner falhar na partida.
func connectors(cfg config, clients awsClients, metrics *metricsWriter) map[core.ActivityRef]core.ActivityHandler {
	secretReader := secrets.NewReader(clients.secrets, cfg.secretPrefix)
	client := outbound.New(secretReader, outbound.Options{PrivateAllowlist: cfg.privateAllowlist})
	emailConnector := email.New(clients.ses, cfg.senderAddress)
	return map[core.ActivityRef]core.ActivityHandler{
		httpRequestV1:   measured(connectorHTTP, httpcall.New(client), metrics),
		httpOperationV1: measured(connectorHTTP, httpcall.NewOperation(client), metrics),
		soapCallV1:      measured(connectorSOAP, soapcall.New(client), metrics),
		emailSendV1:     measured(connectorEmail, emailConnector, metrics),
	}
}

type engineParts struct {
	catalog *catalog.Catalog
	clients awsClients
	logger  *slog.Logger
	metrics *metricsWriter
}

func newRunner(cfg config, parts engineParts) (*core.Runner, error) {
	return core.NewRunner(core.RunnerDeps{
		Catalog:     parts.catalog,
		Handlers:    connectors(cfg, parts.clients, parts.metrics),
		Effects:     dynamo.NewEffects(parts.clients.dynamo, cfg.tableName),
		Slots:       dynamo.NewSlots(parts.clients.dynamo, cfg.tableName),
		Rates:       dynamo.NewRates(parts.clients.dynamo, cfg.tableName),
		Monitor:     engineMonitor{logger: parts.logger},
		Clock:       systemClock{},
		NewHolderID: rand.Text,
	})
}

// standardRefs são as versões do perfil standard, as que esta fila serve.
func standardRefs(activityCatalog core.Catalog) []core.ActivityRef {
	var refs []core.ActivityRef
	for _, ref := range activityCatalog.Refs() {
		if activity, _ := activityCatalog.Find(ref); activity.Profile == standardProfile {
			refs = append(refs, ref)
		}
	}
	return refs
}

// newEngine monta o worker do Temporal com o caso de uso e devolve também o
// fechamento do cliente; as métricas da chamada aos conectores saem em metrics.
type engineObservers struct {
	logger  *slog.Logger
	metrics *metricsWriter
	traces  *tracing
}

func newEngine(ctx context.Context, cfg config, observers engineObservers) (engineWorker, func(), error) {
	logger := observers.logger
	activityCatalog, err := catalog.Load()
	if err != nil {
		return nil, nil, err
	}
	clients, err := newAWSClients(ctx, observers.traces)
	if err != nil {
		return nil, nil, err
	}
	runner, err := newRunner(cfg, engineParts{catalog: activityCatalog, clients: clients, logger: logger, metrics: observers.metrics})
	if err != nil {
		return nil, nil, fmt.Errorf("montar o caso de uso: %w", err)
	}
	interceptors, err := observers.traces.interceptors()
	if err != nil {
		return nil, nil, err
	}
	temporalClient, err := dialTemporal(ctx, cfg, logger)
	if err != nil {
		return nil, nil, err
	}
	engine := worker.New(temporalClient, taskQueue, worker.Options{
		DisableWorkflowWorker:              true,
		MaxConcurrentActivityExecutionSize: maxConcurrentActivities,
		WorkerStopTimeout:                  workerStopTimeout,
		Interceptors:                       interceptors,
	})
	registered := &activities{runner: runner, refs: standardRefs(activityCatalog), logger: logger}
	registered.register(engine)
	return engine, temporalClient.Close, nil
}

func dialTemporal(ctx context.Context, cfg config, logger *slog.Logger) (client.Client, error) {
	ctx, cancel := context.WithTimeout(ctx, temporalDialTimeout)
	defer cancel()
	temporalClient, err := client.DialContext(ctx, client.Options{
		HostPort:  cfg.temporalAddress,
		Namespace: cfg.temporalNamespace,
		Logger:    temporallog.NewStructuredLogger(logger),
	})
	if err != nil {
		return nil, fmt.Errorf("conectar ao Temporal: %w", err)
	}
	return temporalClient, nil
}

// runEngine roda o worker até o ctx acabar; o Stop espera as atividades em
// curso até o WorkerStopTimeout.
func runEngine(ctx context.Context, engine engineWorker, logger *slog.Logger) error {
	if err := engine.Start(); err != nil {
		return fmt.Errorf("iniciar o worker do Temporal: %w", err)
	}
	logger.InfoContext(ctx, "engine_worker_started", "taskQueue", taskQueue)
	<-ctx.Done()
	engine.Stop()
	logger.Info("engine_worker_stopped", "taskQueue", taskQueue)
	return nil
}
