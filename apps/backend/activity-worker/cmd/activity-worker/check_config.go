package main

import (
	"errors"
	"fmt"
	"log/slog"
	"strings"
)

// checkConfig é a configuração do modo HTTP, a Lambda da conferência (ADR
// 0054). Ela não pede o Temporal nem o SES.
type checkConfig struct {
	logLevel         slog.Level
	issuer           string
	oidcURL          string
	taskClientID     string
	runClientID      string
	tableName        string
	secretPrefix     string
	processBaseURL   string
	oauthBaseURL     string
	clientID         string
	clientSecretARN  string
	privateAllowlist []string
	otlpEndpoint     string
}

var checkRequiredKeys = []string{
	"OIDC_ISSUER", "OIDC_URL", "TASK_CLIENT_ID", "RUN_CLIENT_ID", "ACTIVITY_TABLE_NAME", "CONNECTION_SECRET_PREFIX",
	"PROCESS_BASE_URL", "OAUTH_BASE_URL", "WORKER_CLIENT_ID", "WORKER_CLIENT_SECRET_ARN",
}

func loadCheckConfig(lookup lookupFunc) (checkConfig, error) {
	level, levelErr := logLevelFrom(lookup)
	allowlist, allowlistErr := allowlistFrom(lookup)
	values := make(map[string]string, len(checkRequiredKeys))
	problems := []error{levelErr, allowlistErr}
	for _, key := range checkRequiredKeys {
		value, _ := lookup(key)
		values[key] = strings.TrimSpace(value)
		if values[key] == "" {
			problems = append(problems, fmt.Errorf("%s ausente", key))
		}
	}
	if values["RUN_CLIENT_ID"] != "" && values["RUN_CLIENT_ID"] == values["TASK_CLIENT_ID"] {
		problems = append(problems, errors.New("RUN_CLIENT_ID igual a TASK_CLIENT_ID"))
	}
	if err := errors.Join(problems...); err != nil {
		return checkConfig{}, err
	}
	return checkConfig{
		logLevel:         level,
		issuer:           values["OIDC_ISSUER"],
		oidcURL:          values["OIDC_URL"],
		taskClientID:     values["TASK_CLIENT_ID"],
		runClientID:      values["RUN_CLIENT_ID"],
		tableName:        values["ACTIVITY_TABLE_NAME"],
		secretPrefix:     values["CONNECTION_SECRET_PREFIX"],
		processBaseURL:   values["PROCESS_BASE_URL"],
		oauthBaseURL:     values["OAUTH_BASE_URL"],
		clientID:         values["WORKER_CLIENT_ID"],
		clientSecretARN:  values["WORKER_CLIENT_SECRET_ARN"],
		privateAllowlist: allowlist,
		otlpEndpoint:     otlpEndpointFrom(lookup),
	}, nil
}
