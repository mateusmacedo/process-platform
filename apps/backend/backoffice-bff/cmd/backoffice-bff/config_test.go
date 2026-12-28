package main

import (
	"strings"
	"testing"
)

func environment(values map[string]string) func(string) string {
	return func(name string) string { return values[name] }
}

func localEnvironment() map[string]string {
	return map[string]string{
		envPublicBase:      "http://localhost:3000/",
		envIssuer:          "http://localhost:4566/us-east-1_pool",
		envClientID:        "client-1",
		envSecretARN:       "arn:aws:secretsmanager:us-east-1:000000000000:secret:bff",
		envAccessBase:      "http://localhost:4566/_aws/execute-api/api-1/$default",
		envBoardBase:       "http://localhost:4566/_aws/execute-api/api-2/$default",
		envProcessBase:     "http://localhost:4566/_aws/execute-api/api-3/$default",
		envRunBase:         "http://localhost:4566/_aws/execute-api/api-4/$default",
		envTaskBase:        "http://localhost:4566/_aws/execute-api/api-5/$default",
		envIntegrationBase: "http://localhost:4566/_aws/execute-api/api-6/$default",

		envUserPoolID:         "us-east-1_pool",
		envAccountEmailDomain: "process-platform.local",
		envPasswordMinLength:  "8",
		envPasswordCharacters: "lowercase,uppercase,number",
	}
}

func TestLoadConfigMontaAConfiguracaoLocal(t *testing.T) {
	values := localEnvironment()
	values[envLogoutURL] = "http://localhost:4566/cognito-idp/logout"
	values[envRevokeURL] = "http://localhost:4566/cognito-idp/oauth2/revoke"
	values[envBackchannel] = "http://localhost.floci.io:4566"

	settings, err := loadConfig(environment(values))

	if err != nil {
		t.Fatalf("erro inesperado: %v", err)
	}
	if settings.publicBaseURL != "http://localhost:3000" || settings.secureCookies {
		t.Fatalf("em http://localhost os cookies não levam Secure: %+v", settings)
	}
	if settings.oidc.RedirectURL != "http://localhost:3000/auth/callback" ||
		settings.oidc.PostLogoutURL != "http://localhost:3000/entrar" {
		t.Fatalf("endereços de retorno inesperados: %+v", settings.oidc)
	}
	if strings.Join(settings.oidc.Scopes, " ") != defaultScopes {
		t.Fatalf("escopos padrão inesperados: %v", settings.oidc.Scopes)
	}
	if settings.oidc.LogoutURL == "" || settings.oidc.RevocationURL == "" || settings.oidc.BackchannelBaseURL == "" {
		t.Fatalf("endereços opcionais deveriam ser lidos: %+v", settings.oidc)
	}
	if settings.oidc.ClientSecret != "" {
		t.Fatal("o segredo não vem do ambiente")
	}
	if settings.accessBaseURL != "http://localhost:4566/_aws/execute-api/api-1/$default" {
		t.Fatalf("endereço do access inesperado: %q", settings.accessBaseURL)
	}
	if settings.boardBaseURL != "http://localhost:4566/_aws/execute-api/api-2/$default" {
		t.Fatalf("endereço do board inesperado: %q", settings.boardBaseURL)
	}
	if settings.processBaseURL != "http://localhost:4566/_aws/execute-api/api-3/$default" {
		t.Fatalf("endereço do process inesperado: %q", settings.processBaseURL)
	}
	if settings.runBaseURL != "http://localhost:4566/_aws/execute-api/api-4/$default" {
		t.Fatalf("endereço do run inesperado: %q", settings.runBaseURL)
	}
	if settings.taskBaseURL != "http://localhost:4566/_aws/execute-api/api-5/$default" {
		t.Fatalf("endereço do task inesperado: %q", settings.taskBaseURL)
	}
	if settings.integrationBaseURL != "http://localhost:4566/_aws/execute-api/api-6/$default" {
		t.Fatalf("endereço do integration inesperado: %q", settings.integrationBaseURL)
	}
}

func TestLoadConfigLigaCookiesSegurosEmHTTPS(t *testing.T) {
	values := localEnvironment()
	values[envPublicBase] = "https://painel.example.com"
	values[envIssuer] = "https://cognito-idp.us-east-1.amazonaws.com/pool"
	values[envScopes] = "openid  email"

	settings, err := loadConfig(environment(values))

	if err != nil || !settings.secureCookies {
		t.Fatalf("em https os cookies levam Secure: %+v, erro %v", settings, err)
	}
	if len(settings.oidc.Scopes) != 2 {
		t.Fatalf("escopos inesperados: %v", settings.oidc.Scopes)
	}
}

func TestLoadConfigListaTodosOsProblemasDeUmaVez(t *testing.T) {
	_, err := loadConfig(environment(map[string]string{envLogoutURL: "sem-esquema"}))

	if err == nil {
		t.Fatal("esperava erro")
	}
	for _, name := range []string{envPublicBase, envIssuer, envClientID, envSecretARN, envAccessBase, envBoardBase, envProcessBase, envRunBase, envTaskBase, envIntegrationBase, envLogoutURL} {
		if !strings.Contains(err.Error(), name) {
			t.Errorf("o erro deveria citar %s: %v", name, err)
		}
	}
}

func TestLoadConfigRecusaEnderecoInseguro(t *testing.T) {
	cases := map[string]struct {
		name  string
		value string
		want  string
	}{
		"painel em http fora do localhost":  {envPublicBase, "http://painel.example.com", "só aceita http em localhost"},
		"emissor em http fora do localhost": {envIssuer, "http://idp.example.com/pool", "só aceita http em localhost"},
		"painel com outro esquema":          {envPublicBase, "ftp://localhost", "precisa ser https"},
		"painel sem host":                   {envPublicBase, "localhost:3000", "não é um endereço válido"},
		"emissor ilegível":                  {envIssuer, "http://[::1", "não é um endereço válido"},
		"access sem host":                   {envAccessBase, "access", "não é um endereço válido"},
		"board sem host":                    {envBoardBase, "board", "não é um endereço válido"},
		"process sem host":                  {envProcessBase, "process", "não é um endereço válido"},
		"run sem host":                      {envRunBase, "run", "não é um endereço válido"},
		"task sem host":                     {envTaskBase, "task", "não é um endereço válido"},
		"integration sem host":              {envIntegrationBase, "integration", "não é um endereço válido"},
	}
	for label, test := range cases {
		t.Run(label, func(t *testing.T) {
			values := localEnvironment()
			values[test.name] = test.value

			_, err := loadConfig(environment(values))

			if err == nil || !strings.Contains(err.Error(), test.want) {
				t.Fatalf("esperava %q, recebido %v", test.want, err)
			}
		})
	}
}

func TestLoadConfigAceitaLoopbackPorIP(t *testing.T) {
	values := localEnvironment()
	values[envPublicBase] = "http://127.0.0.1:3000"

	if _, err := loadConfig(environment(values)); err != nil {
		t.Fatalf("erro inesperado: %v", err)
	}
}
