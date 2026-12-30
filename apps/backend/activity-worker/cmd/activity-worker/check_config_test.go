package main

import (
	"strings"
	"testing"
)

func checkEnvironment() map[string]string {
	values := map[string]string{}
	for _, key := range checkRequiredKeys {
		values[key] = " " + strings.ToLower(key) + " "
	}
	return values
}

func TestLoadCheckConfigNaoPedeTemporalNemSES(t *testing.T) {
	cfg, err := loadCheckConfig(env(checkEnvironment()))

	if err != nil {
		t.Fatalf("loadCheckConfig: %v", err)
	}
	if cfg.issuer != "oidc_issuer" || cfg.clientSecretARN != "worker_client_secret_arn" || cfg.tableName != "activity_table_name" ||
		cfg.taskClientID != "task_client_id" || cfg.runClientID != "run_client_id" {
		t.Errorf("cfg = %+v", cfg)
	}
}

func TestLoadCheckConfigListaTudoQueFalta(t *testing.T) {
	_, err := loadCheckConfig(env(map[string]string{"LOG_LEVEL": "alto"}))

	if err == nil {
		t.Fatal("sem erro")
	}
	for _, key := range append([]string{"LOG_LEVEL"}, checkRequiredKeys...) {
		if !strings.Contains(err.Error(), key) {
			t.Errorf("falta %s em %v", key, err)
		}
	}
}

func TestLoadCheckConfigRecusaOMesmoClienteNosDoisServicos(t *testing.T) {
	values := checkEnvironment()
	values["RUN_CLIENT_ID"] = values["TASK_CLIENT_ID"]

	_, err := loadCheckConfig(env(values))

	if err == nil || !strings.Contains(err.Error(), "RUN_CLIENT_ID igual a TASK_CLIENT_ID") {
		t.Fatalf("err = %v", err)
	}
}
