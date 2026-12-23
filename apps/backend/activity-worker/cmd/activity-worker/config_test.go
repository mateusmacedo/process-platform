package main

import (
	"log/slog"
	"maps"
	"reflect"
	"strings"
	"testing"
)

func env(values map[string]string) lookupFunc {
	return func(key string) (string, bool) {
		value, ok := values[key]
		return value, ok
	}
}

func requiredEnv(extra map[string]string) map[string]string {
	values := map[string]string{
		"TEMPORAL_ADDRESS":         "temporal:7233",
		"TEMPORAL_NAMESPACE":       "process-platform",
		"ACTIVITY_TABLE_NAME":      "process-platform-local-activity-worker",
		"CONNECTION_SECRET_PREFIX": "process-platform/local/process/connections/",
		"SES_SENDER_ADDRESS":       "no-reply@process-platform.local",
	}
	maps.Copy(values, extra)
	return values
}

func TestLoadConfigLeAsVariaveisObrigatoriasEOsPadroes(t *testing.T) {
	cfg, err := loadConfig(env(requiredEnv(nil)))
	if err != nil {
		t.Fatalf("loadConfig: %v", err)
	}

	want := config{
		port:              "8080",
		logLevel:          slog.LevelInfo,
		temporalAddress:   "temporal:7233",
		temporalNamespace: "process-platform",
		tableName:         "process-platform-local-activity-worker",
		secretPrefix:      "process-platform/local/process/connections/",
		senderAddress:     "no-reply@process-platform.local",
	}
	if !reflect.DeepEqual(cfg, want) {
		t.Fatalf("config = %+v, esperava %+v", cfg, want)
	}
}

func TestLoadConfigLeAsVariaveisOpcionais(t *testing.T) {
	cfg, err := loadConfig(env(requiredEnv(map[string]string{
		"PORT":                   "9090",
		"LOG_LEVEL":              "DEBUG",
		"STAGE":                  "local",
		"AWS_ENDPOINT_URL":       "http://floci:4566",
		"HTTP_PRIVATE_ALLOWLIST": "floci:4566, mock-api:8080 ,",
	})))
	if err != nil {
		t.Fatalf("loadConfig: %v", err)
	}

	if cfg.port != "9090" || cfg.logLevel != slog.LevelDebug {
		t.Fatalf("porta %q e nível %v", cfg.port, cfg.logLevel)
	}
	if !reflect.DeepEqual(cfg.privateAllowlist, []string{"floci:4566", "mock-api:8080"}) {
		t.Fatalf("lista %v", cfg.privateAllowlist)
	}
}

func TestLoadConfigJuntaTodosOsProblemas(t *testing.T) {
	_, err := loadConfig(env(map[string]string{"PORT": "70000", "LOG_LEVEL": "verbose", "TEMPORAL_ADDRESS": " "}))
	if err == nil {
		t.Fatal("esperava erro de configuração")
	}
	for _, name := range []string{"PORT", "LOG_LEVEL", "TEMPORAL_ADDRESS", "TEMPORAL_NAMESPACE", "ACTIVITY_TABLE_NAME", "CONNECTION_SECRET_PREFIX", "SES_SENDER_ADDRESS"} {
		if !strings.Contains(err.Error(), name) {
			t.Errorf("erro %q sem %s", err, name)
		}
	}
}

func TestPortFromRecusaValorInvalido(t *testing.T) {
	for _, raw := range []string{"abc", "0", "65536", "-1"} {
		t.Run(raw, func(t *testing.T) {
			if _, err := portFrom(env(map[string]string{"PORT": raw})); err == nil {
				t.Fatalf("PORT %q aceita", raw)
			}
		})
	}
}

func TestAllowlistFromSoValeNoAmbienteLocal(t *testing.T) {
	local := func(extra map[string]string) map[string]string {
		values := map[string]string{"STAGE": "local", "AWS_ENDPOINT_URL": "http://floci:4566", "HTTP_PRIVATE_ALLOWLIST": "floci:4566"}
		maps.Copy(values, extra)
		return values
	}
	cases := []struct {
		name    string
		values  map[string]string
		problem string
	}{
		{name: "sem AWS_ENDPOINT_URL", values: map[string]string{"STAGE": "local", "HTTP_PRIVATE_ALLOWLIST": "floci:4566"}, problem: "só vale no ambiente local"},
		{name: "sem STAGE", values: map[string]string{"AWS_ENDPOINT_URL": "http://floci:4566", "HTTP_PRIVATE_ALLOWLIST": "floci:4566"}, problem: "só vale no ambiente local"},
		{name: "STAGE de outro ambiente", values: local(map[string]string{"STAGE": "prod"}), problem: "só vale no ambiente local"},
		{name: "endpoint da AWS", values: local(map[string]string{"AWS_ENDPOINT_URL": "https://dynamodb.us-east-1.amazonaws.com"}), problem: "só vale no ambiente local"},
		{name: "endpoint FIPS da AWS", values: local(map[string]string{"AWS_ENDPOINT_URL": "https://dynamodb-fips.us-east-1.amazonaws.com"}), problem: "só vale no ambiente local"},
		{name: "endpoint que não é URL", values: local(map[string]string{"AWS_ENDPOINT_URL": "floci"}), problem: "só vale no ambiente local"},
		{name: "endpoint em IP privado", values: local(map[string]string{"AWS_ENDPOINT_URL": "http://10.0.0.5:4566"}), problem: "só vale no ambiente local"},
		{name: "entrada sem porta", values: local(map[string]string{"HTTP_PRIVATE_ALLOWLIST": "floci"}), problem: `"floci" fora do formato`},
		{name: "porta inválida", values: local(map[string]string{"HTTP_PRIVATE_ALLOWLIST": "floci:0"}), problem: `"floci:0" fora do formato`},
	}
	for _, tc := range cases {
		t.Run(tc.name, func(t *testing.T) {
			_, err := allowlistFrom(env(tc.values))

			if err == nil || !strings.Contains(err.Error(), tc.problem) {
				t.Fatalf("allowlistFrom = %v, esperava %q", err, tc.problem)
			}
		})
	}
}

func TestAllowlistFromAceitaOFlociEmLoopbackOuNaRedeLocal(t *testing.T) {
	for _, endpoint := range []string{"http://floci:4566", "http://FLOCI:4566", "http://localhost.floci.io:4566", "http://localhost:4566", "http://127.0.0.1:4566", "http://[::1]:4566"} {
		t.Run(endpoint, func(t *testing.T) {
			entries, err := allowlistFrom(env(map[string]string{"STAGE": "local", "AWS_ENDPOINT_URL": endpoint, "HTTP_PRIVATE_ALLOWLIST": "mock-api:8080"}))

			if err != nil || !reflect.DeepEqual(entries, []string{"mock-api:8080"}) {
				t.Fatalf("allowlistFrom = %v, %v", entries, err)
			}
		})
	}
}

func TestLoadConfigLeOEnderecoOpcionalDoCollector(t *testing.T) {
	lookup := func(key string) (string, bool) {
		if key == "OTEL_EXPORTER_OTLP_ENDPOINT" {
			return "http://collector:4318", true
		}
		return "", false
	}

	if got := otlpEndpointFrom(lookup); got != "http://collector:4318" {
		t.Fatalf("endereço %q", got)
	}
}
