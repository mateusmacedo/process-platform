package main

import (
	"context"
	"net/http"
	"net/http/httptest"
	"strings"
	"testing"
)

func secretsFrom(reader secretReader, err error) func(context.Context) (secretReader, error) {
	return func(context.Context) (secretReader, error) { return reader, err }
}

func TestBuildRouterMontaOServicoComAConfiguracaoEOSegredo(t *testing.T) {
	secrets := secretWith(`{"client_secret":"s3cr3t"}`)

	router, err := buildRouter(context.Background(), environment(localEnvironment()), secretsFrom(secrets, nil))

	if err != nil {
		t.Fatalf("erro inesperado: %v", err)
	}
	recorder := httptest.NewRecorder()
	router.ServeHTTP(recorder, httptest.NewRequest(http.MethodGet, "/auth/session", nil))
	if recorder.Code != http.StatusUnauthorized {
		t.Fatalf("sem sessão, status esperado 401, recebido %d", recorder.Code)
	}
	if secrets.requested != localEnvironment()[envSecretARN] {
		t.Fatalf("deveria ler o segredo do ARN configurado, leu %q", secrets.requested)
	}
}

func TestBuildRouterSoRegistraAAPIDoPainelComOEndereco(t *testing.T) {
	cases := map[string]struct {
		panelAPI string
		want     int
	}{
		"sem PANEL_API_BASE_URL": {"", http.StatusNotFound},
		"com PANEL_API_BASE_URL": {"http://127.0.0.1:4010", http.StatusUnauthorized},
	}
	for label, test := range cases {
		t.Run(label, func(t *testing.T) {
			values := localEnvironment()
			values[envPanelAPI] = test.panelAPI
			router, err := buildRouter(context.Background(), environment(values), secretsFrom(secretWith(`{"client_secret":"x"}`), nil))
			if err != nil {
				t.Fatalf("erro inesperado: %v", err)
			}
			recorder := httptest.NewRecorder()

			router.ServeHTTP(recorder, httptest.NewRequest(http.MethodGet, "/panel-api/process-definitions", nil))

			if recorder.Code != test.want {
				t.Fatalf("status esperado %d, recebido %d", test.want, recorder.Code)
			}
		})
	}
}

func TestBuildRouterSempreRegistraAsRotasDoBoard(t *testing.T) {
	values := localEnvironment()
	values[envPanelAPI] = ""
	router, err := buildRouter(context.Background(), environment(values), secretsFrom(secretWith(`{"client_secret":"x"}`), nil))
	if err != nil {
		t.Fatalf("erro inesperado: %v", err)
	}
	recorder := httptest.NewRecorder()

	router.ServeHTTP(recorder, httptest.NewRequest(http.MethodGet, "/panel-api/v1/workspaces/ws-1/boards", nil))

	if recorder.Code != http.StatusUnauthorized {
		t.Fatalf("sem sessão, status esperado 401, recebido %d", recorder.Code)
	}
}

func TestBuildRouterFalhaNaPartida(t *testing.T) {
	cases := map[string]struct {
		values  map[string]string
		secrets func(context.Context) (secretReader, error)
		want    string
	}{
		"configuração incompleta": {
			map[string]string{}, secretsFrom(secretWith(`{"client_secret":"x"}`), nil), "configuração inválida",
		},
		"sem cliente do secrets manager": {
			localEnvironment(), secretsFrom(nil, errProviderDown), errProviderDown.Error(),
		},
		"segredo ilegível": {
			localEnvironment(), secretsFrom(secretWith("{"), nil), "JSON válido",
		},
	}
	for name, test := range cases {
		t.Run(name, func(t *testing.T) {
			_, err := buildRouter(context.Background(), environment(test.values), test.secrets)

			if err == nil || !strings.Contains(err.Error(), test.want) {
				t.Fatalf("esperava %q, recebido %v", test.want, err)
			}
		})
	}
}

func TestSecretsManagerMontaOClienteSemChamarAAWS(t *testing.T) {
	t.Setenv("AWS_REGION", "us-east-1")
	t.Setenv("AWS_ACCESS_KEY_ID", "test")
	t.Setenv("AWS_SECRET_ACCESS_KEY", "test")

	reader, err := secretsManager(context.Background())

	if err != nil || reader == nil {
		t.Fatalf("cliente inesperado: %v, erro %v", reader, err)
	}
}
