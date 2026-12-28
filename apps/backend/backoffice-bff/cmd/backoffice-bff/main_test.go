package main

import (
	"context"
	"net/http"
	"net/http/httptest"
	"strings"
	"testing"
)

func secretsFrom(reader secretReader, err error) func(context.Context, *tracing) (awsServices, error) {
	return func(context.Context, *tracing) (awsServices, error) { return awsServices{secrets: reader}, err }
}

func TestBuildRouterMontaOServicoComAConfiguracaoEOSegredo(t *testing.T) {
	secrets := secretWith(`{"client_secret":"s3cr3t"}`)

	router, _, err := buildRouter(context.Background(), environment(localEnvironment()), secretsFrom(secrets, nil))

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

func TestBuildRouterRegistraAsRotasDeCadaServicoDoPainel(t *testing.T) {
	cases := map[string]string{
		"board":   "/panel-api/v1/workspaces/ws-1/boards",
		"process": "/panel-api/v1/workspaces/ws-1/processes",
		"run":     "/panel-api/v1/workspaces/ws-1/runs",
		"task":    "/panel-api/v1/workspaces/ws-1/tasks/run-1.act-1",
		"caixa":   "/panel-api/v1/workspaces/ws-1/me/tasks",
	}
	for label, path := range cases {
		t.Run(label, func(t *testing.T) {
			router, _, err := buildRouter(context.Background(), environment(localEnvironment()), secretsFrom(secretWith(`{"client_secret":"x"}`), nil))
			if err != nil {
				t.Fatalf("erro inesperado: %v", err)
			}
			recorder := httptest.NewRecorder()

			router.ServeHTTP(recorder, httptest.NewRequest(http.MethodGet, path, nil))

			if recorder.Code != http.StatusUnauthorized {
				t.Fatalf("sem sessão, status esperado 401, recebido %d", recorder.Code)
			}
		})
	}
}

func TestBuildRouterNaoRegistraMaisAsRotasAntigasDasDefinicoes(t *testing.T) {
	router, _, err := buildRouter(context.Background(), environment(localEnvironment()), secretsFrom(secretWith(`{"client_secret":"x"}`), nil))
	if err != nil {
		t.Fatalf("erro inesperado: %v", err)
	}
	recorder := httptest.NewRecorder()

	router.ServeHTTP(recorder, httptest.NewRequest(http.MethodGet, "/panel-api/process-definitions", nil))

	if recorder.Code != http.StatusNotFound {
		t.Fatalf("a rota antiga deveria responder 404, recebido %d", recorder.Code)
	}
}

func TestBuildRouterRespondeAsRotasDoLoginAntigoComoRotaQueNaoExiste(t *testing.T) {
	router, _, err := buildRouter(context.Background(), environment(localEnvironment()), secretsFrom(secretWith(`{"client_secret":"x"}`), nil))
	if err != nil {
		t.Fatalf("erro inesperado: %v", err)
	}
	for _, path := range []string{"/auth/login", "/auth/callback"} {
		t.Run(path, func(t *testing.T) {
			response := serveRequest(router, httptest.NewRequest(http.MethodGet, path, nil)).Result()

			if response.StatusCode != http.StatusNotFound || errorCode(t, response) != "not_found" {
				t.Fatalf("esperava 404 not_found, recebido %d", response.StatusCode)
			}
		})
	}
}

func TestBuildRouterFalhaNaPartida(t *testing.T) {
	cases := map[string]struct {
		values  map[string]string
		secrets func(context.Context, *tracing) (awsServices, error)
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
			_, _, err := buildRouter(context.Background(), environment(test.values), test.secrets)

			if err == nil || !strings.Contains(err.Error(), test.want) {
				t.Fatalf("esperava %q, recebido %v", test.want, err)
			}
		})
	}
}

func TestAWSClientsMontaOsClientesSemChamarAAWS(t *testing.T) {
	t.Setenv("AWS_REGION", "us-east-1")
	t.Setenv("AWS_ACCESS_KEY_ID", "test")
	t.Setenv("AWS_SECRET_ACCESS_KEY", "test")

	services, err := awsClients(context.Background(), nil)

	if err != nil || services.secrets == nil || services.identity == nil {
		t.Fatalf("clientes inesperados: %+v, erro %v", services, err)
	}
}
