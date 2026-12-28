package main

import (
	"errors"
	"net/http"
	"net/http/httptest"
	"strings"
	"testing"

	"apps/backend/backoffice-bff/internal/core"
)

// NOTE: o máximo que a API do provedor documenta para a sessão do desafio, o
// maior nome de usuário do pool e o maior cookie, nome e valor, que o navegador
// aceita.
const (
	longestChallengeSession = 4096
	longestPoolUsername     = 128
	longestBrowserCookie    = 4096
)

func requestWithCookiesOf(response *http.Response) *http.Request {
	request := httptest.NewRequest(http.MethodPost, newPasswordPath, nil)
	for _, cookie := range writtenCookies(response) {
		request.AddCookie(cookie)
	}
	return request
}

func writtenCookies(response *http.Response) []*http.Cookie {
	var written []*http.Cookie
	for _, cookie := range response.Cookies() {
		if cookie.MaxAge > 0 {
			written = append(written, cookie)
		}
	}
	return written
}

func requireProtectedStepCookie(t *testing.T, cookie *http.Cookie) {
	t.Helper()
	if size := len(cookie.Name) + len(cookie.Value); size > longestBrowserCookie {
		t.Fatalf("o navegador recusa o cookie de %d bytes", size)
	}
	if !cookie.HttpOnly || !cookie.Secure || cookie.SameSite != http.SameSiteStrictMode {
		t.Fatalf("cookie sem proteção: %+v", cookie)
	}
	if cookie.MaxAge != 600 || cookie.Path != "/" || !strings.HasPrefix(cookie.Name, hostPrefix) {
		t.Fatalf("atributos inesperados: %+v", cookie)
	}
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

			written := writtenCookies(recorder.Result())
			if len(written) != test.parts {
				t.Fatalf("esperava %d cookies, recebido %d", test.parts, len(written))
			}
			for _, cookie := range written {
				requireProtectedStepCookie(t, cookie)
			}
			if sessionCookies.passwordStep(requestWithCookiesOf(recorder.Result())) != test.step {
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
