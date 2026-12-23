package main

import (
	"errors"
	"fmt"
	"log/slog"
	"net"
	"net/netip"
	"net/url"
	"strconv"
	"strings"
)

// lookupFunc lê uma variável de ambiente; é o os.LookupEnv no processo e um
// mapa nos testes.
type lookupFunc func(key string) (string, bool)

const defaultPort = "8080"

// config é a configuração do worker, lida do ambiente uma vez, na partida.
// Os valores vêm do contrato SSM, que o Terraform põe na task do ECS.
type config struct {
	port              string
	logLevel          slog.Level
	temporalAddress   string
	temporalNamespace string
	tableName         string
	secretPrefix      string
	senderAddress     string
	privateAllowlist  []string
	otlpEndpoint      string
}

// loadConfig lê e valida o ambiente num ponto só.
//
// WHY: os problemas são juntados, e não devolvidos um a um, para a partida
// falhar uma vez só, com a lista inteira no log.
func loadConfig(lookup lookupFunc) (config, error) {
	port, portErr := portFrom(lookup)
	level, levelErr := logLevelFrom(lookup)
	required, requiredErr := requiredFrom(lookup)
	allowlist, allowlistErr := allowlistFrom(lookup)
	if err := errors.Join(portErr, levelErr, requiredErr, allowlistErr); err != nil {
		return config{}, err
	}
	return config{
		port:              port,
		logLevel:          level,
		temporalAddress:   required["TEMPORAL_ADDRESS"],
		temporalNamespace: required["TEMPORAL_NAMESPACE"],
		tableName:         required["ACTIVITY_TABLE_NAME"],
		secretPrefix:      required["CONNECTION_SECRET_PREFIX"],
		senderAddress:     required["SES_SENDER_ADDRESS"],
		privateAllowlist:  allowlist,
		otlpEndpoint:      otlpEndpointFrom(lookup),
	}, nil
}

// WHY: sem o endereço do Collector o tracing fica desligado (ADR 0052).
func otlpEndpointFrom(lookup lookupFunc) string {
	endpoint, _ := lookup("OTEL_EXPORTER_OTLP_ENDPOINT")
	return endpoint
}

var requiredKeys = []string{"TEMPORAL_ADDRESS", "TEMPORAL_NAMESPACE", "ACTIVITY_TABLE_NAME", "CONNECTION_SECRET_PREFIX", "SES_SENDER_ADDRESS"}

func requiredFrom(lookup lookupFunc) (map[string]string, error) {
	values := make(map[string]string, len(requiredKeys))
	var missing []error
	for _, key := range requiredKeys {
		value, _ := lookup(key)
		value = strings.TrimSpace(value)
		if value == "" {
			missing = append(missing, fmt.Errorf("%s ausente", key))
			continue
		}
		values[key] = value
	}
	return values, errors.Join(missing...)
}

// portFrom lê PORT, com 8080 quando falta.
func portFrom(lookup lookupFunc) (string, error) {
	raw, ok := lookup("PORT")
	if !ok || raw == "" {
		return defaultPort, nil
	}
	if !validPort(raw) {
		return "", fmt.Errorf("PORT %q inválida: use um número de 1 a 65535", raw)
	}
	return raw, nil
}

func validPort(raw string) bool {
	port, err := strconv.Atoi(raw)
	return err == nil && port >= 1 && port <= 65535
}

// logLevelFrom lê LOG_LEVEL (debug, info, warn ou error, sem diferenciar
// maiúsculas), com info quando falta.
func logLevelFrom(lookup lookupFunc) (slog.Level, error) {
	raw, ok := lookup("LOG_LEVEL")
	if !ok || raw == "" {
		return slog.LevelInfo, nil
	}
	var level slog.Level
	if err := level.UnmarshalText([]byte(raw)); err != nil {
		return 0, fmt.Errorf("LOG_LEVEL %q inválido: use debug, info, warn ou error", raw)
	}
	return level, nil
}

// allowlistFrom lê HTTP_PRIVATE_ALLOWLIST, a lista de host:porta internos que
// o conector HTTP pode chamar, separada por vírgula.
//
// WHY: a lista abre o conector para a rede interna; ela só é aceita com
// STAGE=local explícito e AWS_ENDPOINT_URL no Floci (loopback, o nome floci
// da rede local ou o localhost.floci.io que ele injeta na Lambda). AWS_ENDPOINT_URL sozinha não prova o ambiente: na AWS
// ela aponta para endpoint FIPS ou de VPC. Fora do local, a partida falha em
// vez de abrir a brecha.
func allowlistFrom(lookup lookupFunc) ([]string, error) {
	raw, _ := lookup("HTTP_PRIVATE_ALLOWLIST")
	entries := splitList(raw)
	if len(entries) == 0 {
		return nil, nil
	}
	stage, _ := lookup("STAGE")
	endpoint, _ := lookup("AWS_ENDPOINT_URL")
	if strings.TrimSpace(stage) != localStage || !localEndpoint(endpoint) {
		return nil, errors.New("HTTP_PRIVATE_ALLOWLIST só vale no ambiente local, com STAGE=local e AWS_ENDPOINT_URL do Floci")
	}
	var problems []error
	for _, entry := range entries {
		host, port, err := net.SplitHostPort(entry)
		if err != nil || host == "" || !validPort(port) {
			problems = append(problems, fmt.Errorf("HTTP_PRIVATE_ALLOWLIST com %q fora do formato host:porta", entry))
		}
	}
	return entries, errors.Join(problems...)
}

func splitList(raw string) []string {
	var entries []string
	for _, entry := range strings.Split(raw, ",") {
		if trimmed := strings.TrimSpace(entry); trimmed != "" {
			entries = append(entries, trimmed)
		}
	}
	return entries
}

const (
	localStage      = "local"
	flociHost       = "floci"
	flociLambdaHost = "localhost.floci.io"
	localhostAlias  = "localhost"
)

func localEndpoint(raw string) bool {
	parsed, err := url.Parse(strings.TrimSpace(raw))
	if err != nil || (parsed.Scheme != "http" && parsed.Scheme != "https") {
		return false
	}
	host := strings.ToLower(parsed.Hostname())
	if host == flociHost || host == flociLambdaHost || host == localhostAlias {
		return true
	}
	ip, err := netip.ParseAddr(host)
	return err == nil && ip.IsLoopback()
}
