package main

import (
	"context"
	"errors"
	"fmt"
	"io"
	"log/slog"
	"net"
	"net/http"
	"os"
	"os/signal"
	"strings"
	"syscall"
	"time"
)

// healthCommand é o subcomando que o health check do orquestrador chama.
//
// WHY: a imagem distroless não tem shell nem curl; o próprio binário consulta
// o /health do processo que está no ar.
const healthCommand = "health"

const healthPath = "/health"

// WHY: o orquestrador espera 30 s entre o SIGTERM e o SIGKILL (stopTimeout da
// task do ECS); a drenagem termina antes disso.
const drainTimeout = 25 * time.Second

// WHY: o health check do orquestrador tem prazo próprio; a consulta desiste
// antes dele, para sair com código 1 em vez de ser morta.
const healthCheckTimeout = 3 * time.Second

const readHeaderTimeout = 5 * time.Second

const (
	exitOK    = 0
	exitError = 1
	exitUsage = 2
)

// run devolve o código de saída do processo: 0 no fim limpo, 1 na falha e 2
// no uso errado da linha de comando.
func run(ctx context.Context, args []string, lookup lookupFunc, stdout io.Writer) int {
	if len(args) == 0 {
		return start(ctx, lookup, stdout)
	}
	if len(args) == 1 && args[0] == healthCommand {
		return runHealthCheck(ctx, lookup, stdout)
	}
	newLogger(stdout, slog.LevelInfo).Error("unknown_command", "command", strings.Join(args, " "))
	return exitUsage
}

// start escolhe o modo do processo: a conferência na Lambda, onde o runtime
// sempre define AWS_LAMBDA_RUNTIME_API, ou o worker do Temporal.
func start(ctx context.Context, lookup lookupFunc, stdout io.Writer) int {
	if _, onLambda := lookup("AWS_LAMBDA_RUNTIME_API"); onLambda {
		return runFunction(ctx, lookup, stdout)
	}
	return runWorkerProcess(ctx, lookup, stdout)
}

func runWorkerProcess(ctx context.Context, lookup lookupFunc, stdout io.Writer) int {
	cfg, err := loadConfig(lookup)
	if err != nil {
		newLogger(stdout, slog.LevelInfo).Error("config_invalid", "error", err)
		return exitError
	}
	logger := newLogger(stdout, cfg.logLevel)

	ctx, stop := signal.NotifyContext(ctx, os.Interrupt, syscall.SIGTERM)
	defer stop()

	listener, err := net.Listen("tcp", ":"+cfg.port)
	if err != nil {
		logger.Error("worker_failed", "error", err)
		return exitError
	}
	traces, err := startTracing(ctx, cfg.otlpEndpoint, logger)
	if err != nil {
		logger.Error("worker_failed", "error", errors.Join(err, listener.Close()))
		return exitError
	}
	engine, closeEngine, err := newEngine(ctx, cfg, engineObservers{logger: logger, metrics: newMetricsWriter(stdout, metricsService), traces: traces})
	if err != nil {
		logger.Error("worker_failed", "error", errors.Join(err, listener.Close()))
		return exitError
	}
	defer closeEngine()

	work := func(ctx context.Context) error {
		err := runEngine(ctx, engine, logger)
		traces.flush(ctx, logger)
		return err
	}
	if err := serve(ctx, logger, listener, work); err != nil {
		logger.Error("worker_failed", "error", err)
		return exitError
	}
	return exitOK
}

// serve atende o /health e roda o trabalho do worker até o ctx ser cancelado.
// No cancelamento, o trabalho drena o que está em curso e o servidor do health
// fecha por último, para o orquestrador não matar a réplica no meio da
// drenagem.
func serve(ctx context.Context, logger *slog.Logger, listener net.Listener, work func(context.Context) error) error {
	server := newHealthServer()
	served := make(chan error, 1)
	go func() {
		served <- server.Serve(listener)
	}()
	logger.Info("worker_started", "addr", listener.Addr().String())

	workErr := work(ctx)
	shutdownErr := shutdownServer(ctx, server)
	serveErr := <-served
	if errors.Is(serveErr, http.ErrServerClosed) {
		serveErr = nil
	}
	if err := errors.Join(workErr, shutdownErr, serveErr); err != nil {
		return err
	}
	logger.Info("worker_stopped")
	return nil
}

// shutdownServer fecha o servidor do health com prazo próprio.
//
// WHY: o ctx recebido já foi cancelado pelo SIGTERM; sem desligar o
// cancelamento, o Shutdown desistiria na hora.
func shutdownServer(ctx context.Context, server *http.Server) error {
	shutdownCtx, cancel := context.WithTimeout(context.WithoutCancel(ctx), drainTimeout)
	defer cancel()
	return server.Shutdown(shutdownCtx)
}

func newHealthServer() *http.Server {
	mux := http.NewServeMux()
	mux.HandleFunc("GET "+healthPath, health)
	return &http.Server{Handler: mux, ReadHeaderTimeout: readHeaderTimeout}
}

func health(w http.ResponseWriter, _ *http.Request) {
	w.WriteHeader(http.StatusNoContent)
}

func runHealthCheck(ctx context.Context, lookup lookupFunc, stdout io.Writer) int {
	logger := newLogger(stdout, slog.LevelInfo)
	port, err := portFrom(lookup)
	if err != nil {
		logger.Error("health_check_failed", "error", err)
		return exitError
	}
	if err := checkHealth(ctx, "http://127.0.0.1:"+port+healthPath); err != nil {
		logger.Error("health_check_failed", "error", err)
		return exitError
	}
	return exitOK
}

// checkHealth consulta o /health do processo no ar e aceita só resposta 2xx.
func checkHealth(ctx context.Context, url string) error {
	ctx, cancel := context.WithTimeout(ctx, healthCheckTimeout)
	defer cancel()
	request, err := http.NewRequestWithContext(ctx, http.MethodGet, url, nil)
	if err != nil {
		return fmt.Errorf("health: %w", err)
	}
	response, err := http.DefaultClient.Do(request)
	if err != nil {
		return fmt.Errorf("health: %w", err)
	}
	defer response.Body.Close()
	if response.StatusCode < 200 || response.StatusCode > 299 {
		return fmt.Errorf("health respondeu %d", response.StatusCode)
	}
	return nil
}

// newLogger escreve JSON no stdout (contrato de container do ADR 0008), no
// formato mínimo comum: time, level em minúsculas e message.
func newLogger(w io.Writer, level slog.Level) *slog.Logger {
	return slog.New(traceHandler{slog.NewJSONHandler(w, &slog.HandlerOptions{Level: level, ReplaceAttr: formatAttr})})
}

// WHY: lista de permissão, e não de bloqueio: um campo novo nasce redigido e só
// aparece no log depois que alguém decide que é seguro. O valor de uma chave
// permitida segue sendo de quem loga, então nunca anexe segredo nem corpo de
// mensagem inteiro. Os grupos, em ordem: partida e erro; correlação com os
// logs do run e do task; tentativa de atividade; chaves do log do SDK do
// Temporal.
//
// NOTE: `runId` é a execução da plataforma (a do run); `RunID`, do SDK, é a
// execução do workflow no Temporal.
var safeKeys = map[string]bool{
	"addr":    true,
	"command": true,
	"error":   true,

	"workspaceId":  true,
	"runId":        true,
	"activationId": true,
	"connectionId": true,
	"personId":     true,
	"requestId":    true,
	"caller":       true,
	"result":       true,
	"purpose":      true,
	"cells":        true,
	"distinct":     true,
	"accepted":     true,
	"refused":      true,
	"unavailable":  true,
	"codes":        true,

	"activity":     true,
	"operationRef": true,
	"effectKey":    true,
	"attempt":      true,
	"durationMs":   true,
	"kind":         true,
	"code":         true,
	"fields":       true,
	"step":         true,
	"taskQueue":    true,
	"traceId":      true,
	"spanId":       true,
	"total":        true,

	"Namespace":    true,
	"TaskQueue":    true,
	"WorkerID":     true,
	"WorkerType":   true,
	"ActivityType": true,
	"ActivityID":   true,
	"Attempt":      true,
	"WorkflowID":   true,
	"RunID":        true,
	"Error":        true,
	"TraceID":      true,
	"SpanID":       true,
}

const redacted = "[redacted]"

func formatAttr(groups []string, attr slog.Attr) slog.Attr {
	if len(groups) == 0 {
		switch attr.Key {
		case slog.TimeKey:
			return attr
		case slog.MessageKey:
			return slog.Attr{Key: "message", Value: attr.Value}
		case slog.LevelKey:
			if level, ok := attr.Value.Any().(slog.Level); ok {
				return slog.String("level", strings.ToLower(level.String()))
			}
		}
	}
	if !safeKeys[attr.Key] {
		return slog.String(attr.Key, redacted)
	}
	return attr
}
