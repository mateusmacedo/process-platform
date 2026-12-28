package main

import (
	"bytes"
	"context"
	"encoding/json"
	"errors"
	"net/http"
	"net/http/httptest"
	"os"
	"regexp"
	"slices"
	"strings"
	"testing"
	"time"

	"apps/backend/backoffice-bff/internal/core"
)

// NOTE: valores falsos que nenhuma linha de log, medida ou trace pode levar.
const (
	typedAccount  = "ana.falsa@exemplo.com"
	typedPassword = "Senha-Falsa-123"
	typedCode     = "987654"
)

var errIdentityDown = errors.New("provedor fora do ar")

type stubPasswords struct {
	signIn         core.PasswordSignIn
	tokens         core.Tokens
	err            error
	endSessionsErr error
	step           core.PasswordStep
}

func (s *stubPasswords) SignIn(context.Context, string, string) (core.PasswordSignIn, error) {
	return s.signIn, s.err
}

func (s *stubPasswords) ReplaceTemporaryPassword(_ context.Context, step core.PasswordStep, _ string) (core.Tokens, error) {
	s.step = step
	return s.tokens, s.err
}

func (s *stubPasswords) SendResetCode(context.Context, string) error { return s.err }

func (s *stubPasswords) ResetPassword(context.Context, string, string, string) error { return s.err }

func (s *stubPasswords) EndAllSessions(context.Context, string) error { return s.endSessionsErr }

func signInRouter(t *testing.T, passwords core.PasswordProvider, mode signInMode, metrics *bytes.Buffer) http.Handler {
	t.Helper()
	protection, err := crossOriginProtection("http://localhost:3000")
	if err != nil {
		t.Fatalf("barreira de origem: %v", err)
	}
	rule := core.PasswordRule{MinLength: 8, Lowercase: true, Uppercase: true, Number: true}
	routes := signInRoutes{access: core.NewAccountAccess(passwords, "process-platform.local", rule), mode: mode}
	return measureRefusals(newRouter(authHandlers{}, protection, routes), newMetricsWriter(metrics, metricsService))
}

func postJSON(path, body string) *http.Request {
	return httptest.NewRequest(http.MethodPost, path, strings.NewReader(body))
}

func signInRequest() *http.Request {
	return postJSON(signInPath, `{"account":"`+typedAccount+`","password":"`+typedPassword+`","returnTo":"/quadros"}`)
}

func newPasswordRequest(step core.PasswordStep) *http.Request {
	recorder := httptest.NewRecorder()
	_ = cookies{}.setPasswordStep(recorder, step)
	request := postJSON(newPasswordPath, `{"password":"`+typedPassword+`","returnTo":"/quadros"}`)
	for _, cookie := range recorder.Result().Cookies() {
		request.AddCookie(cookie)
	}
	return request
}

func resetCodeRequest() *http.Request {
	return postJSON(passwordResetCodePath, `{"account":"`+typedAccount+`"}`)
}

func passwordResetRequest() *http.Request {
	return postJSON(passwordResetPath, `{"account":"`+typedAccount+`","code":"`+typedCode+`","password":"`+typedPassword+`"}`)
}

func pendingStep() core.PasswordStep {
	return core.PasswordStep{Username: "sub-1", Session: "sessao-do-desafio"}
}

func newTokens() core.Tokens {
	return core.Tokens{AccessToken: "access-1", IDToken: "id-1", RefreshToken: "refresh-1", ExpiresIn: time.Hour}
}

func assertBody(t *testing.T, response *http.Response, status int, body string) {
	t.Helper()
	var got bytes.Buffer
	_, _ = got.ReadFrom(response.Body)
	if response.StatusCode != status || strings.TrimSpace(got.String()) != body {
		t.Fatalf("esperava %d %s, recebido %d %s", status, body, response.StatusCode, got.String())
	}
	if response.Header.Get("Cache-Control") != "no-store" {
		t.Fatal("a resposta de entrar não pode ficar guardada")
	}
}

func assertCookie(t *testing.T, response *http.Response, name, value string) {
	t.Helper()
	cookie := cookieNamed(response, name)
	if cookie == nil {
		t.Fatalf("esperava o cookie %s", name)
	}
	if cookie.Value != value || value == "" && cookie.MaxAge >= 0 {
		t.Fatalf("cookie %s inesperado: %+v", name, cookie)
	}
}

func assertLogged(t *testing.T, output *bytes.Buffer, level, message, reason string) {
	t.Helper()
	for line := range strings.Lines(output.String()) {
		var entry map[string]any
		if json.Unmarshal([]byte(line), &entry) != nil || entry["message"] != message {
			continue
		}
		if entry["level"] != level || reason != "" && entry["reason"] != reason {
			t.Fatalf("linha inesperada: %s", line)
		}
		return
	}
	t.Fatalf("faltou a linha %s: %s", message, output.String())
}

func TestSignInOptionsDizComoSeEntraEARegraDaSenha(t *testing.T) {
	for _, mode := range []signInMode{signInByPanel, signInByProvider} {
		t.Run(string(mode), func(t *testing.T) {
			captureLogs(t, "error")
			router := signInRouter(t, &stubPasswords{}, mode, &bytes.Buffer{})

			response := serveRequest(router, httptest.NewRequest(http.MethodGet, signInPath, nil)).Result()

			assertBody(t, response, http.StatusOK,
				`{"mode":"`+string(mode)+`","passwordRule":{"minLength":8,"lowercase":true,"uppercase":true,"number":true,"symbol":false}}`)
		})
	}
}

func TestSignInAbreASessao(t *testing.T) {
	output := captureLogs(t, "info")
	router := signInRouter(t, &stubPasswords{signIn: core.PasswordSignIn{Tokens: newTokens()}}, signInByPanel, &bytes.Buffer{})

	response := serveRequest(router, signInRequest()).Result()

	assertBody(t, response, http.StatusOK, `{"status":"signed_in","returnTo":"/quadros"}`)
	assertCookie(t, response, accessCookie, "access-1")
	assertCookie(t, response, idCookie, "id-1")
	assertCookie(t, response, refreshCookie, "refresh-1")
	assertCookie(t, response, passwordStepCookies[0], "")
	assertLogged(t, output, "info", "sign_in_completed", "")
}

func TestSignInComSenhaTemporariaGuardaOPassoSemAbrirASessao(t *testing.T) {
	output := captureLogs(t, "info")
	step := pendingStep()
	router := signInRouter(t, &stubPasswords{signIn: core.PasswordSignIn{PasswordStep: &step}}, signInByPanel, &bytes.Buffer{})

	response := serveRequest(router, signInRequest()).Result()

	assertBody(t, response, http.StatusOK, `{"status":"new_password_required"}`)
	if cookieNamed(response, accessCookie) != nil {
		t.Fatal("a senha temporária não abre a sessão")
	}
	if got := (cookies{}).passwordStep(requestWithCookiesOf(response)); got != step {
		t.Fatalf("passo inesperado: %+v", got)
	}
	assertLogged(t, output, "info", "sign_in_new_password_required", "")
}

func TestSignInComPassoQueNaoCabeRespondeFalha(t *testing.T) {
	output := captureLogs(t, "info")
	step := core.PasswordStep{Username: "sub-1", Session: strings.Repeat("s", 6000)}
	router := signInRouter(t, &stubPasswords{signIn: core.PasswordSignIn{PasswordStep: &step}}, signInByPanel, &bytes.Buffer{})

	response := serveRequest(router, signInRequest()).Result()

	if response.StatusCode != http.StatusBadGateway || errorCode(t, response) != codeIdentityUnavailable {
		t.Fatalf("status inesperado: %d", response.StatusCode)
	}
	assertLogged(t, output, "error", "sign_in_failed", "")
}

func TestReplaceTemporaryPasswordAbreASessaoEApagaOPasso(t *testing.T) {
	output := captureLogs(t, "info")
	passwords := &stubPasswords{tokens: newTokens()}
	router := signInRouter(t, passwords, signInByPanel, &bytes.Buffer{})

	response := serveRequest(router, newPasswordRequest(pendingStep())).Result()

	assertBody(t, response, http.StatusOK, `{"status":"signed_in","returnTo":"/quadros"}`)
	assertCookie(t, response, accessCookie, "access-1")
	assertCookie(t, response, passwordStepCookies[0], "")
	if passwords.step != pendingStep() {
		t.Fatalf("o passo deveria vir do cookie, recebido %+v", passwords.step)
	}
	assertLogged(t, output, "info", "temporary_password_replaced", "")
}

func TestReplaceTemporaryPasswordSoApagaOPassoVencido(t *testing.T) {
	cases := map[string]struct {
		err     error
		cleared bool
	}{
		"passo vencido":       {core.ErrPasswordStepExpired, true},
		"senha fora da regra": {&core.PasswordRuleError{}, false},
		"provedor fora do ar": {errIdentityDown, false},
	}
	for name, test := range cases {
		t.Run(name, func(t *testing.T) {
			captureLogs(t, "error")
			router := signInRouter(t, &stubPasswords{err: test.err}, signInByPanel, &bytes.Buffer{})

			response := serveRequest(router, newPasswordRequest(pendingStep())).Result()

			if cleared := cookieNamed(response, passwordStepCookies[0]) != nil; cleared != test.cleared {
				t.Fatalf("passo apagado: %v, esperado %v", cleared, test.cleared)
			}
		})
	}
}

func TestRequestResetCodeRespondeIgualExistaOuNaoAConta(t *testing.T) {
	cases := map[string]struct {
		err    error
		reason string
	}{
		"conta existente":        {nil, ""},
		"conta inexistente":      {core.ErrUnknownAccount, "unknown_account"},
		"conta desativada":       {core.ErrAccountInactive, "account_inactive"},
		"senha ainda temporária": {core.ErrTemporaryPasswordPending, "temporary_password_pending"},
		"sem e-mail confirmado":  {core.ErrResetCodeNotDeliverable, "code_not_deliverable"},
	}
	for name, test := range cases {
		t.Run(name, func(t *testing.T) {
			output := captureLogs(t, "info")
			var metrics bytes.Buffer
			router := signInRouter(t, &stubPasswords{err: test.err}, signInByPanel, &metrics)

			response := serveRequest(router, resetCodeRequest()).Result()

			assertBody(t, response, http.StatusNoContent, "")
			if len(response.Cookies()) != 0 {
				t.Fatalf("a resposta não pode mudar com a conta: %v", response.Cookies())
			}
			if test.reason == "" {
				assertLogged(t, output, "info", "password_reset_code_requested", "")
				return
			}
			assertLogged(t, output, "warn", "password_reset_code_refused", test.reason)
			assertRefusalLine(t, &metrics, refusal{code: test.reason, status: http.StatusNoContent, route: "POST " + passwordResetCodePath})
		})
	}
}

func TestResetPasswordEncerraASessaoDesteNavegador(t *testing.T) {
	cases := map[string]struct {
		endSessionsErr error
		body           string
	}{
		"sessões encerradas":     {nil, `{"otherSessionsEnded":true}`},
		"sessões não encerradas": {errIdentityDown, `{"otherSessionsEnded":false}`},
	}
	for name, test := range cases {
		t.Run(name, func(t *testing.T) {
			output := captureLogs(t, "info")
			router := signInRouter(t, &stubPasswords{endSessionsErr: test.endSessionsErr}, signInByPanel, &bytes.Buffer{})

			response := serveRequest(router, passwordResetRequest()).Result()

			assertBody(t, response, http.StatusOK, test.body)
			for _, name := range []string{accessCookie, idCookie, refreshCookie, passwordStepCookies[0], passwordStepCookies[1]} {
				assertCookie(t, response, name, "")
			}
			assertLogged(t, output, "info", "password_reset_completed", "")
			if test.endSessionsErr != nil {
				assertLogged(t, output, "error", "password_reset_sessions_not_ended", "")
			}
		})
	}
}

func TestRecusaDeAcessoTemStatusCodigoLinhaDeLogEMedida(t *testing.T) {
	cases := []struct {
		label   string
		request *http.Request
		err     error
		status  int
		code    string
		event   string
	}{
		{"senha errada", signInRequest(), core.ErrInvalidCredentials, 401, "invalid_credentials", "sign_in_refused"},
		{"conta desativada", signInRequest(), core.ErrAccountInactive, 403, "account_inactive", "sign_in_refused"},
		{"temporária vencida", signInRequest(), core.ErrTemporaryPasswordExpired, 403, "temporary_password_expired", "sign_in_refused"},
		{"senha a redefinir", signInRequest(), core.ErrPasswordResetRequired, 403, "password_reset_required", "sign_in_refused"},
		{"tentativas demais", signInRequest(), core.ErrTooManyAttempts, 429, "too_many_attempts", "sign_in_refused"},
		{"conta em branco", postJSON(signInPath, `{"account":" ","password":"x"}`), nil, 400, "invalid_input", "sign_in_refused"},
		{"passo vencido", newPasswordRequest(pendingStep()), core.ErrPasswordStepExpired, 401, "password_step_expired", "temporary_password_refused"},
		{"sem o passo", postJSON(newPasswordPath, `{"password":"`+typedPassword+`"}`), nil, 401, "password_step_expired", "temporary_password_refused"},
		{"provedor recusa a senha", newPasswordRequest(pendingStep()), &core.PasswordRuleError{}, 422, "password_rule_not_met", "temporary_password_refused"},
		{"pedidos de código demais", resetCodeRequest(), core.ErrTooManyAttempts, 429, "too_many_attempts", "password_reset_code_refused"},
		{"código errado", passwordResetRequest(), core.ErrInvalidResetCode, 422, "invalid_reset_code", "password_reset_refused"},
		{"código vencido", passwordResetRequest(), core.ErrResetCodeExpired, 422, "reset_code_expired", "password_reset_refused"},
	}
	for _, test := range cases {
		t.Run(test.label, func(t *testing.T) {
			output := captureLogs(t, "info")
			var metrics bytes.Buffer
			router := signInRouter(t, &stubPasswords{err: test.err}, signInByPanel, &metrics)

			response := serveRequest(router, test.request).Result()

			if code := errorCode(t, response); response.StatusCode != test.status || code != test.code {
				t.Fatalf("esperava %d %s, recebido %d %s", test.status, test.code, response.StatusCode, code)
			}
			assertLogged(t, output, "warn", test.event, test.code)
			assertRefusalLine(t, &metrics, refusal{code: test.code, status: test.status, route: "POST " + test.request.URL.Path})
		})
	}
}

func TestFalhaDoProvedorResponde502SemODetalhe(t *testing.T) {
	cases := map[string]struct {
		request *http.Request
		event   string
	}{
		"entrar":            {signInRequest(), "sign_in_failed"},
		"trocar temporária": {newPasswordRequest(pendingStep()), "temporary_password_failed"},
		"pedir o código":    {resetCodeRequest(), "password_reset_code_failed"},
		"definir a senha":   {passwordResetRequest(), "password_reset_failed"},
	}
	for name, test := range cases {
		t.Run(name, func(t *testing.T) {
			output := captureLogs(t, "info")
			recorder := serveRequest(signInRouter(t, &stubPasswords{err: errIdentityDown}, signInByPanel, &bytes.Buffer{}), test.request)

			if recorder.Code != http.StatusBadGateway || strings.Contains(recorder.Body.String(), errIdentityDown.Error()) {
				t.Fatalf("resposta inesperada: %d %s", recorder.Code, recorder.Body)
			}
			if code := errorCode(t, recorder.Result()); code != codeIdentityUnavailable {
				t.Fatalf("código inesperado: %s", code)
			}
			assertLogged(t, output, "error", test.event, "")
		})
	}
}

func TestCorpoForaDoContratoERecusado(t *testing.T) {
	longPassword := strings.Repeat("a", maxPasswordLength+1)
	cases := []struct {
		label, path, body string
		status            int
	}{
		{"sem corpo", signInPath, ``, 400},
		{"nulo", signInPath, `null`, 400},
		{"campo desconhecido", signInPath, `{"account":"a","password":"b","admin":true}`, 400},
		{"dois objetos", signInPath, `{"account":"a","password":"b"}{}`, 400},
		{"lixo depois", signInPath, `{"account":"a","password":"b"}x`, 400},
		{"sem senha", signInPath, `{"account":"a"}`, 400},
		{"conta longa demais", signInPath, `{"account":"` + strings.Repeat("a", maxAccountLength+1) + `","password":"b"}`, 400},
		{"senha longa demais", signInPath, `{"account":"a","password":"` + longPassword + `"}`, 400},
		{"destino longo demais", signInPath, `{"account":"a","password":"b","returnTo":"/` + strings.Repeat("a", maxReturnToLength) + `"}`, 400},
		{"corpo grande demais", signInPath, `{"account":"` + strings.Repeat("a", maxAccessBodyBytes) + `"}`, 413},
		{"senha nova ausente", newPasswordPath, `{}`, 400},
		{"conta ausente no pedido", passwordResetCodePath, `{}`, 400},
		{"código longo demais", passwordResetPath, `{"account":"a","code":"` + strings.Repeat("1", maxResetCodeLength+1) + `","password":"b"}`, 400},
	}
	for _, test := range cases {
		t.Run(test.label, func(t *testing.T) {
			captureLogs(t, "error")
			router := signInRouter(t, &stubPasswords{}, signInByPanel, &bytes.Buffer{})

			if response := serveRequest(router, postJSON(test.path, test.body)); response.Code != test.status {
				t.Fatalf("esperava %d, recebido %d", test.status, response.Code)
			}
		})
	}
}

func TestSenhaForaDaRegraDizOQueFalta(t *testing.T) {
	captureLogs(t, "error")
	router := signInRouter(t, &stubPasswords{}, signInByPanel, &bytes.Buffer{})

	response := serveRequest(router, postJSON(passwordResetPath, `{"account":"a","code":"1","password":" abc"}`))

	want := "A senha nova precisa ter pelo menos 8 caracteres, ter uma letra maiúscula, ter um número, não começar nem terminar com espaço"
	if response.Code != http.StatusUnprocessableEntity || !strings.Contains(response.Body.String(), want) {
		t.Fatalf("resposta inesperada: %d %s", response.Code, response.Body)
	}
}

func TestRequirementTextCobreCadaItemDaRegra(t *testing.T) {
	seen := map[string]bool{}
	for _, requirement := range []core.PasswordRequirement{
		core.RequiresMinLength, core.RequiresLowercase, core.RequiresUppercase,
		core.RequiresNumber, core.RequiresSymbol, core.RequiresNoEdgeSpace, "desconhecido",
	} {
		seen[requirementText(requirement, 8)] = true
	}
	if len(seen) != 7 {
		t.Fatalf("cada item deveria ter o próprio texto: %v", seen)
	}
}

func TestLoginPelaPaginaDoProvedorNaoTemAsRotasDeSenha(t *testing.T) {
	requests := []*http.Request{signInRequest(), newPasswordRequest(pendingStep()), resetCodeRequest(), passwordResetRequest()}
	for _, request := range requests {
		t.Run(request.URL.Path, func(t *testing.T) {
			captureLogs(t, "error")
			router := signInRouter(t, &stubPasswords{}, signInByProvider, &bytes.Buffer{})

			response := serveRequest(router, request).Result()

			if response.StatusCode != http.StatusNotFound || errorCode(t, response) != "not_found" {
				t.Fatalf("esperava 404 not_found, recebido %d", response.StatusCode)
			}
		})
	}
}

func TestEntrarRecusaPedidoDeOutraOrigem(t *testing.T) {
	captureLogs(t, "error")
	router := signInRouter(t, &stubPasswords{signIn: core.PasswordSignIn{Tokens: newTokens()}}, signInByPanel, &bytes.Buffer{})
	request := signInRequest()
	request.Header.Set("Origin", "https://fora.com")
	request.Header.Set("Sec-Fetch-Site", "cross-site")

	response := serveRequest(router, request).Result()

	if response.StatusCode != http.StatusForbidden || errorCode(t, response) != "forbidden" || len(response.Cookies()) != 0 {
		t.Fatalf("esperava 403 sem cookie, recebido %d", response.StatusCode)
	}
}

func TestSenhaCodigoEContaNaoVazamNoLogNemNaMedida(t *testing.T) {
	step := pendingStep()
	outcomes := map[string]*stubPasswords{
		"certo":     {signIn: core.PasswordSignIn{Tokens: newTokens()}, tokens: newTokens()},
		"passo":     {signIn: core.PasswordSignIn{PasswordStep: &step}},
		"recusa":    {err: core.ErrTooManyAttempts},
		"falha":     {err: errIdentityDown},
		"sem saída": {endSessionsErr: errIdentityDown},
	}
	secrets := []string{typedAccount, typedPassword, typedCode, step.Session, step.Username, "access-1", "id-1", "refresh-1"}
	for name, passwords := range outcomes {
		t.Run(name, func(t *testing.T) {
			output := captureLogs(t, "debug")
			var metrics bytes.Buffer
			router := signInRouter(t, passwords, signInByPanel, &metrics)

			for _, request := range []*http.Request{signInRequest(), newPasswordRequest(step), resetCodeRequest(), passwordResetRequest()} {
				serveRequest(router, request)
			}

			for _, secret := range secrets {
				if strings.Contains(output.String(), secret) || strings.Contains(metrics.String(), secret) {
					t.Fatalf("%q apareceu no log ou na medida", secret)
				}
			}
		})
	}
}

var contractAuthErrorCode = regexp.MustCompile(`(?m)^    AuthErrorCode:\n      type: string\n      enum:\n((?:      - \w+\n)+)`)

func TestCodigosDeAcessoSaoOsDoContrato(t *testing.T) {
	contract, err := os.ReadFile(bffContractPath)
	if err != nil {
		t.Fatalf("contrato ilegível: %v", err)
	}
	match := contractAuthErrorCode.FindSubmatch(contract)
	if match == nil {
		t.Fatal("o contrato deveria listar os códigos de AuthErrorCode")
	}
	listed := strings.Fields(strings.ReplaceAll(string(match[1]), "- ", ""))
	emitted := []string{"forbidden", "not_found", codeIdentityUnavailable, codePasswordRuleNotMet}
	for _, refusal := range accessRefusals {
		if !slices.Contains(emitted, refusal.code) {
			emitted = append(emitted, refusal.code)
		}
	}
	slices.Sort(emitted)

	if !slices.Equal(emitted, listed) {
		t.Fatalf("o BFF emite %v e o contrato lista %v", emitted, listed)
	}
}
