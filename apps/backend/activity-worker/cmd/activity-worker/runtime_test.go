package main

import (
	"bytes"
	"context"
	"encoding/json"
	"errors"
	"log/slog"
	"net"
	"net/http"
	"net/http/httptest"
	"net/url"
	"strconv"
	"strings"
	"testing"
	"time"
)

func freePort(t *testing.T) string {
	t.Helper()
	listener, err := net.Listen("tcp", "127.0.0.1:0")
	if err != nil {
		t.Fatalf("listen: %v", err)
	}
	port := strconv.Itoa(listener.Addr().(*net.TCPAddr).Port)
	if err := listener.Close(); err != nil {
		t.Fatalf("close: %v", err)
	}
	return port
}

func portOf(t *testing.T, server *httptest.Server) string {
	t.Helper()
	parsed, err := url.Parse(server.URL)
	if err != nil {
		t.Fatalf("url: %v", err)
	}
	return parsed.Port()
}

func canceledContext() context.Context {
	ctx, cancel := context.WithCancel(context.Background())
	cancel()
	return ctx
}

func discardLogger() *slog.Logger {
	return newLogger(&bytes.Buffer{}, slog.LevelInfo)
}

func waitForCancel(ctx context.Context) error {
	<-ctx.Done()
	return nil
}

func TestRunFalhaQuandoOMotorNaoSobe(t *testing.T) {
	t.Setenv("AWS_REGION", "us-east-1")
	var out bytes.Buffer
	values := requiredEnv(map[string]string{"PORT": freePort(t), "TEMPORAL_ADDRESS": "127.0.0.1:1"})
	ctx, cancel := context.WithTimeout(context.Background(), 2*time.Second)
	defer cancel()

	code := run(ctx, nil, env(values), &out)

	if code != exitError || !strings.Contains(out.String(), `"worker_failed"`) {
		t.Fatalf("código %d, log %s", code, out.String())
	}
	if !strings.Contains(out.String(), "conectar ao Temporal") {
		t.Fatalf("log sem a causa: %s", out.String())
	}
}

func TestRunFalhaComConfiguracaoInvalida(t *testing.T) {
	var out bytes.Buffer

	code := run(context.Background(), nil, env(map[string]string{"PORT": "porta"}), &out)

	if code != exitError || !strings.Contains(out.String(), `"config_invalid"`) {
		t.Fatalf("código %d, log %s", code, out.String())
	}
}

func TestRunFalhaComPortaOcupada(t *testing.T) {
	busy, err := net.Listen("tcp", ":0")
	if err != nil {
		t.Fatalf("listen: %v", err)
	}
	t.Cleanup(func() { _ = busy.Close() })
	port := strconv.Itoa(busy.Addr().(*net.TCPAddr).Port)
	var out bytes.Buffer

	code := run(canceledContext(), nil, env(requiredEnv(map[string]string{"PORT": port})), &out)

	if code != exitError || !strings.Contains(out.String(), `"worker_failed"`) {
		t.Fatalf("código %d, log %s", code, out.String())
	}
}

func TestRunRecusaComandoDesconhecido(t *testing.T) {
	var out bytes.Buffer

	code := run(context.Background(), []string{"migrate"}, env(nil), &out)

	if code != exitUsage || !strings.Contains(out.String(), `"unknown_command"`) {
		t.Fatalf("código %d, log %s", code, out.String())
	}
}

func TestServeRespondeOHealthEnquantoOTrabalhoRoda(t *testing.T) {
	listener, err := net.Listen("tcp", "127.0.0.1:0")
	if err != nil {
		t.Fatalf("listen: %v", err)
	}
	var out bytes.Buffer
	ctx, cancel := context.WithCancel(context.Background())
	done := make(chan error, 1)
	go func() {
		done <- serve(ctx, newLogger(&out, slog.LevelInfo), listener, waitForCancel)
	}()

	healthErr := checkHealth(context.Background(), "http://"+listener.Addr().String()+"/health")
	cancel()

	if healthErr != nil {
		t.Fatalf("health: %v", healthErr)
	}
	if err := <-done; err != nil {
		t.Fatalf("serve: %v", err)
	}
	for _, message := range []string{`"worker_started"`, `"worker_stopped"`} {
		if !strings.Contains(out.String(), message) {
			t.Errorf("log sem %s: %s", message, out.String())
		}
	}
}

func TestServeDevolveAFalhaDoTrabalhoEFechaOHealth(t *testing.T) {
	listener, err := net.Listen("tcp", "127.0.0.1:0")
	if err != nil {
		t.Fatalf("listen: %v", err)
	}
	startFailed := errors.New("worker não iniciou")

	err = serve(context.Background(), discardLogger(), listener, func(context.Context) error { return startFailed })

	if !errors.Is(err, startFailed) {
		t.Fatalf("serve = %v", err)
	}
	if checkHealth(context.Background(), "http://"+listener.Addr().String()+"/health") == nil {
		t.Fatal("o health continuou no ar")
	}
}

func TestRunHealthSaiComZeroQuandoOHealthResponde(t *testing.T) {
	server := httptest.NewServer(http.HandlerFunc(health))
	t.Cleanup(server.Close)

	code := run(context.Background(), []string{healthCommand}, env(map[string]string{"PORT": portOf(t, server)}), &bytes.Buffer{})

	if code != exitOK {
		t.Fatalf("código %d, esperava %d", code, exitOK)
	}
}

func TestRunHealthSaiComUmQuandoOHealthFalha(t *testing.T) {
	failing := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, _ *http.Request) {
		w.WriteHeader(http.StatusServiceUnavailable)
	}))
	t.Cleanup(failing.Close)

	cases := map[string]map[string]string{
		"status de erro": {"PORT": portOf(t, failing)},
		"processo fora":  {"PORT": freePort(t)},
		"porta inválida": {"PORT": "porta"},
	}
	for name, values := range cases {
		t.Run(name, func(t *testing.T) {
			var out bytes.Buffer

			code := run(context.Background(), []string{healthCommand}, env(values), &out)

			if code != exitError || !strings.Contains(out.String(), `"health_check_failed"`) {
				t.Fatalf("código %d, log %s", code, out.String())
			}
		})
	}
}

func TestCheckHealthRecusaEnderecoInvalido(t *testing.T) {
	if err := checkHealth(context.Background(), "://sem-esquema"); err == nil {
		t.Fatal("esperava erro de endereço")
	}
}

func TestNewLoggerUsaOFormatoMinimoERedigeCampoForaDaLista(t *testing.T) {
	var out bytes.Buffer

	newLogger(&out, slog.LevelInfo).Warn("health_check_failed", "error", "falhou", "secret", "valor")

	var line map[string]any
	if err := json.Unmarshal(out.Bytes(), &line); err != nil {
		t.Fatalf("log não é JSON: %v", err)
	}
	expected := map[string]any{"level": "warn", "message": "health_check_failed", "error": "falhou", "secret": redacted}
	for key, value := range expected {
		if line[key] != value {
			t.Errorf("%s = %v, esperava %v", key, line[key], value)
		}
	}
	if _, ok := line["time"]; !ok {
		t.Error("log sem time")
	}
}

func TestNewLoggerDeixaPassarAsChavesDeCorrelacao(t *testing.T) {
	for _, key := range []string{"workspaceId", "runId", "activationId", "effectKey"} {
		t.Run(key, func(t *testing.T) {
			var out bytes.Buffer

			newLogger(&out, slog.LevelInfo).Info("activity_completed", key, "valor-1")

			var line map[string]any
			if err := json.Unmarshal(out.Bytes(), &line); err != nil {
				t.Fatalf("log não é JSON: %v", err)
			}
			if line[key] != "valor-1" {
				t.Fatalf("%s deveria sair sem redação: %v", key, line)
			}
		})
	}
}
