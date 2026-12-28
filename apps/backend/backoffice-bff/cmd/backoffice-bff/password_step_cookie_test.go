package main

import (
	"errors"
	"net/http"
	"net/http/httptest"
	"strings"
	"testing"

	"apps/backend/backoffice-bff/internal/core"
)

// NOTE: o máximo que a API do provedor documenta para a sessão do desafio, e o
// maior nome de usuário do pool.
const (
	longestChallengeSession = 4096
	longestPoolUsername     = 128
)

func requestWithCookiesOf(response *http.Response) *http.Request {
	request := httptest.NewRequest(http.MethodPost, newPasswordPath, nil)
	for _, cookie := range response.Cookies() {
		if cookie.MaxAge > 0 {
			request.AddCookie(cookie)
		}
	}
	return request
}

func TestPasswordStepVoltaInteiroDosCookies(t *testing.T) {
	cases := map[string]struct {
		step  core.PasswordStep
		parts int
	}{
		"sessão comum":       {core.PasswordStep{Username: "sub-1", Session: strings.Repeat("s", 1000)}, 1},
		"a maior da API":     {core.PasswordStep{Username: strings.Repeat("u", longestPoolUsername), Session: strings.Repeat("s", longestChallengeSession)}, 2},
		"símbolos na sessão": {core.PasswordStep{Username: "sub-1", Session: `a;b",c\ =d`}, 1},
	}
	for name, test := range cases {
		t.Run(name, func(t *testing.T) {
			sessionCookies := cookies{secure: true}
			recorder := httptest.NewRecorder()

			if err := sessionCookies.setPasswordStep(recorder, test.step); err != nil {
				t.Fatalf("erro inesperado: %v", err)
			}

			written := 0
			for _, cookie := range recorder.Result().Cookies() {
				if len(cookie.Name)+len(cookie.Value) > 4096 {
					t.Fatalf("o navegador recusa o cookie de %d bytes", len(cookie.Name)+len(cookie.Value))
				}
				if cookie.MaxAge <= 0 {
					continue
				}
				written++
				if cookie.MaxAge != 600 || !cookie.HttpOnly || !cookie.Secure || cookie.SameSite != http.SameSiteStrictMode ||
					cookie.Path != "/" || !strings.HasPrefix(cookie.Name, hostPrefix) {
					t.Fatalf("atributos inesperados: %+v", cookie)
				}
			}
			if written != test.parts {
				t.Fatalf("esperava %d cookies, recebido %d", test.parts, written)
			}
			if got := sessionCookies.passwordStep(requestWithCookiesOf(recorder.Result())); got != test.step {
				t.Fatal("o passo deveria voltar igual")
			}
		})
	}
}

func TestPasswordStepAcimaDoMaximoFalhaSemGravar(t *testing.T) {
	recorder := httptest.NewRecorder()

	err := cookies{}.setPasswordStep(recorder, core.PasswordStep{Username: "sub-1", Session: strings.Repeat("s", 6000)})

	if !errors.Is(err, errPasswordStepTooLong) || len(recorder.Result().Cookies()) != 0 {
		t.Fatalf("esperava a falha sem cookie, recebido %v", err)
	}
}

func TestPasswordStepIlegivelViraOPassoVazio(t *testing.T) {
	cases := map[string]string{"não é base64": "%%%", "não é JSON": "YWJj", "ausente": ""}
	for name, value := range cases {
		t.Run(name, func(t *testing.T) {
			request := httptest.NewRequest(http.MethodPost, newPasswordPath, nil)
			if value != "" {
				request.AddCookie(&http.Cookie{Name: passwordStepCookies[0], Value: value})
			}

			if got := (cookies{}).passwordStep(request); got != (core.PasswordStep{}) {
				t.Fatalf("esperava o passo vazio, recebido %+v", got)
			}
		})
	}
}
