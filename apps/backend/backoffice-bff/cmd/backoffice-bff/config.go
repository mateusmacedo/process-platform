package main

import (
	"errors"
	"fmt"
	"net/url"
	"strings"

	"apps/backend/backoffice-bff/internal/oidc"
)

// config é lida do ambiente em um só ponto e validada na partida.
//
// NOTE: publicBaseURL é a origem do painel, por onde o navegador alcança o
// BFF; secureCookies só fica desligado com o painel em http://localhost;
// accessBaseURL é o endereço da API de autorização; boardBaseURL, o do serviço
// de quadros; processBaseURL, o do serviço de processos; runBaseURL, o do
// serviço de execuções; taskBaseURL, o do serviço de tarefas; integrationBaseURL,
// o do serviço de integrações; tracesEndpoint, o do Collector, que é opcional e,
// vazio, desliga o tracing; signIn, o login por senha.
type config struct {
	publicBaseURL      string
	secureCookies      bool
	clientSecretARN    string
	accessBaseURL      string
	boardBaseURL       string
	processBaseURL     string
	runBaseURL         string
	taskBaseURL        string
	integrationBaseURL string
	tracesEndpoint     string
	oidc               oidc.Config
	signIn             signInConfig
}

const (
	callbackPath  = "/auth/callback"
	signedOutPath = "/entrar"
	defaultScopes = "openid email profile"

	envPublicBase      = "PUBLIC_BASE_URL"
	envIssuer          = "OIDC_ISSUER"
	envClientID        = "OIDC_CLIENT_ID"
	envSecretARN       = "OIDC_CLIENT_SECRET_ARN"
	envScopes          = "OIDC_SCOPES"
	envLogoutURL       = "OIDC_LOGOUT_URL"
	envRevokeURL       = "OIDC_REVOCATION_URL"
	envBackchannel     = "OIDC_BACKCHANNEL_BASE_URL"
	envAccessBase      = "ACCESS_BASE_URL"
	envBoardBase       = "BOARD_BASE_URL"
	envProcessBase     = "PROCESS_BASE_URL"
	envRunBase         = "RUN_BASE_URL"
	envTaskBase        = "TASK_BASE_URL"
	envIntegrationBase = "INTEGRATION_BASE_URL"
	envTracesEndpoint  = "OTEL_EXPORTER_OTLP_ENDPOINT"
)

// WHY: todos os problemas voltam de uma vez, para a partida falhar com a
// lista completa do que falta.
func loadConfig(getenv func(string) string) (config, error) {
	environment := environmentReader{getenv: getenv}

	publicBase := strings.TrimSuffix(environment.required(envPublicBase), "/")
	issuer := environment.required(envIssuer)
	clientID := environment.required(envClientID)
	secretARN := environment.required(envSecretARN)
	accessBase := environment.requiredURL(envAccessBase)
	boardBase := environment.requiredURL(envBoardBase)
	processBase := environment.requiredURL(envProcessBase)
	runBase := environment.requiredURL(envRunBase)
	taskBase := environment.requiredURL(envTaskBase)
	integrationBase := environment.requiredURL(envIntegrationBase)
	secureCookies := environment.checkOrigin(envPublicBase, publicBase)
	environment.checkOrigin(envIssuer, issuer)

	settings := config{
		publicBaseURL:      publicBase,
		secureCookies:      secureCookies,
		clientSecretARN:    secretARN,
		accessBaseURL:      accessBase,
		boardBaseURL:       boardBase,
		processBaseURL:     processBase,
		runBaseURL:         runBase,
		taskBaseURL:        taskBase,
		integrationBaseURL: integrationBase,
		tracesEndpoint:     environment.optionalURL(envTracesEndpoint),
		oidc: oidc.Config{
			Issuer:             issuer,
			ClientID:           clientID,
			RedirectURL:        publicBase + callbackPath,
			PostLogoutURL:      publicBase + signedOutPath,
			Scopes:             environment.scopes(),
			LogoutURL:          environment.optionalURL(envLogoutURL),
			RevocationURL:      environment.optionalURL(envRevokeURL),
			BackchannelBaseURL: environment.optionalURL(envBackchannel),
		},
		signIn: environment.signIn(),
	}
	if len(environment.problems) > 0 {
		return config{}, errors.Join(environment.problems...)
	}
	return settings, nil
}

type environmentReader struct {
	getenv   func(string) string
	problems []error
}

func (e *environmentReader) value(name string) string {
	return strings.TrimSpace(e.getenv(name))
}

func (e *environmentReader) required(name string) string {
	value := e.value(name)
	if value == "" {
		e.problems = append(e.problems, fmt.Errorf("%s é obrigatória", name))
	}
	return value
}

func (e *environmentReader) optionalURL(name string) string {
	value := e.value(name)
	if value == "" {
		return ""
	}
	if parsed, err := url.Parse(value); err != nil || parsed.Host == "" {
		e.problems = append(e.problems, fmt.Errorf("%s não é um endereço válido", name))
	}
	return value
}

func (e *environmentReader) requiredURL(name string) string {
	if e.required(name) == "" {
		return ""
	}
	return e.optionalURL(name)
}

func (e *environmentReader) scopes() []string {
	scopes := strings.Fields(e.getenv(envScopes))
	if len(scopes) == 0 {
		return strings.Fields(defaultScopes)
	}
	return scopes
}

// checkOrigin registra o problema do endereço e diz se ele é https.
func (e *environmentReader) checkOrigin(name, raw string) bool {
	if raw == "" {
		return false
	}
	isHTTPS, err := originScheme(name, raw)
	if err != nil {
		e.problems = append(e.problems, err)
	}
	return isHTTPS
}

// WHY: http só vale no ambiente local; fora dele, o cookie de sessão e o
// código de autorização trafegariam em texto claro.
func originScheme(name, raw string) (bool, error) {
	parsed, err := url.Parse(raw)
	if err != nil || parsed.Host == "" {
		return false, fmt.Errorf("%s não é um endereço válido", name)
	}
	switch parsed.Scheme {
	case "https":
		return true, nil
	case "http":
		if isLoopback(parsed.Hostname()) {
			return false, nil
		}
		return false, fmt.Errorf("%s só aceita http em localhost", name)
	default:
		return false, fmt.Errorf("%s precisa ser https", name)
	}
}

func isLoopback(host string) bool {
	return host == "localhost" || host == "127.0.0.1"
}
