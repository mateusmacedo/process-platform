package main

import (
	"strings"
	"testing"

	"apps/backend/backoffice-bff/internal/core"
)

func TestLoadConfigMontaOLoginPorSenha(t *testing.T) {
	settings, err := loadConfig(environment(localEnvironment()))

	if err != nil {
		t.Fatalf("erro inesperado: %v", err)
	}
	want := signInConfig{
		mode:         signInByPanel,
		userPoolID:   "us-east-1_pool",
		emailDomain:  "process-platform.local",
		passwordRule: core.PasswordRule{MinLength: 8, Lowercase: true, Uppercase: true, Number: true},
	}
	if settings.signIn != want {
		t.Fatalf("login por senha inesperado: %+v", settings.signIn)
	}
}

func TestLoadConfigAceitaAPaginaDoProvedorEOSimbolo(t *testing.T) {
	values := localEnvironment()
	values[envSignInMode] = "provider"
	values[envPasswordCharacters] = " number , symbol "

	settings, err := loadConfig(environment(values))

	if err != nil || settings.signIn.mode != signInByProvider {
		t.Fatalf("modo inesperado: %+v, erro %v", settings.signIn, err)
	}
	if want := (core.PasswordRule{MinLength: 8, Number: true, Symbol: true}); settings.signIn.passwordRule != want {
		t.Fatalf("regra inesperada: %+v", settings.signIn.passwordRule)
	}
}

func TestLoadConfigRecusaOLoginPorSenhaMalConfigurado(t *testing.T) {
	cases := map[string]struct{ name, value string }{
		"modo desconhecido":        {envSignInMode, "outro"},
		"sem user pool":            {envUserPoolID, ""},
		"sem domínio":              {envAccountEmailDomain, ""},
		"domínio com arroba":       {envAccountEmailDomain, "@process-platform.local"},
		"sem tamanho mínimo":       {envPasswordMinLength, ""},
		"tamanho que não é número": {envPasswordMinLength, "oito"},
		"tamanho pequeno demais":   {envPasswordMinLength, "5"},
		"tamanho grande demais":    {envPasswordMinLength, "100"},
		"sem tipos de caractere":   {envPasswordCharacters, ""},
		"tipo desconhecido":        {envPasswordCharacters, "lowercase,emoji"},
	}
	for name, test := range cases {
		t.Run(name, func(t *testing.T) {
			values := localEnvironment()
			values[test.name] = test.value

			_, err := loadConfig(environment(values))

			if err == nil || !strings.Contains(err.Error(), test.name) {
				t.Fatalf("esperava o problema em %s, recebido %v", test.name, err)
			}
		})
	}
}
