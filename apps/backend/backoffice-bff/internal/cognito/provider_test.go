package cognito

import (
	"context"
	"encoding/json"
	"errors"
	"io"
	"net/http"
	"net/http/httptest"
	"strings"
	"sync/atomic"
	"testing"
	"time"

	"github.com/aws/aws-sdk-go-v2/aws"
	"github.com/aws/aws-sdk-go-v2/credentials"
	"github.com/aws/aws-sdk-go-v2/service/cognitoidentityprovider"

	"apps/backend/backoffice-bff/internal/core"
)

const (
	poolID       = "us-east-1_pool"
	clientID     = "client-1"
	clientSecret = "s3cr3t"
	password     = "Senha-Falsa-123"
	account      = "ana@exemplo.com"
)

// NOTE: calculado fora deste código, com
// `printf 'ana@exemplo.comclient-1' | openssl dgst -sha256 -hmac s3cr3t -binary | base64`.
const accountSecretHash = "/Zh0/J86ZzxffM02Yj2AEemfNv4UrFisxEZJbdmalhk="

// fakeAPI responde como a API do Cognito: o alvo vem no cabeçalho e o erro, no
// campo `__type` do corpo.
type fakeAPI struct {
	status int
	body   string
	calls  atomic.Int32
	target string
	sent   map[string]any
}

func (f *fakeAPI) ServeHTTP(w http.ResponseWriter, r *http.Request) {
	f.calls.Add(1)
	f.target = strings.TrimPrefix(r.Header.Get("X-Amz-Target"), "AWSCognitoIdentityProviderService.")
	body, _ := io.ReadAll(r.Body)
	f.sent = map[string]any{}
	_ = json.Unmarshal(body, &f.sent)
	w.Header().Set("Content-Type", "application/x-amz-json-1.1")
	w.WriteHeader(f.status)
	_, _ = io.WriteString(w, f.body)
}

func accepted(body string) *fakeAPI { return &fakeAPI{status: http.StatusOK, body: body} }

func refused(code, message string) *fakeAPI {
	body, _ := json.Marshal(map[string]string{"__type": code, "message": message})
	return &fakeAPI{status: http.StatusBadRequest, body: string(body)}
}

func providerFor(t *testing.T, api http.Handler, timeout time.Duration) *Provider {
	t.Helper()
	server := httptest.NewServer(api)
	t.Cleanup(server.Close)
	client := cognitoidentityprovider.New(cognitoidentityprovider.Options{
		Region:       "us-east-1",
		BaseEndpoint: aws.String(server.URL),
		Credentials:  credentials.NewStaticCredentialsProvider("test", "test", ""),
	})
	return NewProvider(client, Config{UserPoolID: poolID, ClientID: clientID, ClientSecret: clientSecret, Timeout: timeout})
}

const tokensBody = `{"AuthenticationResult":{"AccessToken":"access-1","IdToken":"id-1","RefreshToken":"refresh-1","ExpiresIn":3600,"TokenType":"Bearer"},"ChallengeParameters":{}}`

func assertTokens(t *testing.T, tokens core.Tokens) {
	t.Helper()
	want := core.Tokens{AccessToken: "access-1", IDToken: "id-1", RefreshToken: "refresh-1", ExpiresIn: time.Hour}
	if tokens != want {
		t.Fatalf("tokens inesperados: %+v", tokens)
	}
}

func parameters(t *testing.T, sent map[string]any, field string) map[string]any {
	t.Helper()
	values, ok := sent[field].(map[string]any)
	if !ok {
		t.Fatalf("o pedido deveria levar %s: %v", field, sent)
	}
	return values
}

func TestSignInUsaOFluxoAdministrativoComOSegredoDoClient(t *testing.T) {
	api := accepted(tokensBody)

	result, err := providerFor(t, api, time.Second).SignIn(context.Background(), account, password)

	if err != nil || result.PasswordStep != nil {
		t.Fatalf("resultado inesperado: %+v, erro %v", result, err)
	}
	assertTokens(t, result.Tokens)
	if api.target != "AdminInitiateAuth" || api.sent["AuthFlow"] != "ADMIN_USER_PASSWORD_AUTH" ||
		api.sent["UserPoolId"] != poolID || api.sent["ClientId"] != clientID {
		t.Fatalf("pedido inesperado: %s", api.target)
	}
	sent := parameters(t, api.sent, "AuthParameters")
	if sent["USERNAME"] != account || sent["PASSWORD"] != password || sent["SECRET_HASH"] != accountSecretHash {
		t.Fatal("o login deveria levar a conta, a senha e a prova do segredo do client")
	}
}

func TestSignInComSenhaTemporariaDevolveOPassoComONomeDoPool(t *testing.T) {
	cases := map[string]struct{ parameters, want string }{
		"com o nome do pool": {`{"USER_ID_FOR_SRP":"sub-1"}`, "sub-1"},
		"sem o nome do pool": {`{}`, account},
	}
	for name, test := range cases {
		t.Run(name, func(t *testing.T) {
			api := accepted(`{"ChallengeName":"NEW_PASSWORD_REQUIRED","Session":"sessao-1","ChallengeParameters":` + test.parameters + `}`)

			result, err := providerFor(t, api, time.Second).SignIn(context.Background(), account, password)

			if err != nil || result.PasswordStep == nil || *result.PasswordStep != (core.PasswordStep{Username: test.want, Session: "sessao-1"}) {
				t.Fatalf("passo inesperado: %+v, erro %v", result.PasswordStep, err)
			}
		})
	}
}

func TestSignInFalhaComUmPassoQueOPainelNaoAtende(t *testing.T) {
	api := accepted(`{"ChallengeName":"SOFTWARE_TOKEN_MFA","Session":"sessao-1","ChallengeParameters":{}}`)

	_, err := providerFor(t, api, time.Second).SignIn(context.Background(), account, password)

	if err == nil || !strings.Contains(err.Error(), "SOFTWARE_TOKEN_MFA") {
		t.Fatalf("esperava a falha com o nome do passo, recebido %v", err)
	}
}

func TestReplaceTemporaryPasswordRespondeAoDesafio(t *testing.T) {
	api := accepted(tokensBody)

	tokens, err := providerFor(t, api, time.Second).ReplaceTemporaryPassword(context.Background(),
		core.PasswordStep{Username: account, Session: "sessao-1"}, password)

	if err != nil {
		t.Fatalf("erro inesperado: %v", err)
	}
	assertTokens(t, tokens)
	if api.target != "AdminRespondToAuthChallenge" || api.sent["ChallengeName"] != "NEW_PASSWORD_REQUIRED" || api.sent["Session"] != "sessao-1" {
		t.Fatalf("pedido inesperado: %s", api.target)
	}
	sent := parameters(t, api.sent, "ChallengeResponses")
	if sent["USERNAME"] != account || sent["NEW_PASSWORD"] != password || sent["SECRET_HASH"] != accountSecretHash {
		t.Fatal("a resposta deveria levar a conta, a senha nova e a prova do segredo do client")
	}
}

func TestRecuperacaoPedeOCodigoDefineASenhaEEncerraAsSessoes(t *testing.T) {
	cases := map[string]struct {
		call   func(*Provider) error
		target string
		want   map[string]any
	}{
		"pedir o código": {
			func(p *Provider) error { return p.SendResetCode(context.Background(), account) },
			"ForgotPassword",
			map[string]any{"ClientId": clientID, "Username": account, "SecretHash": accountSecretHash},
		},
		"definir a senha": {
			func(p *Provider) error { return p.ResetPassword(context.Background(), account, "123456", password) },
			"ConfirmForgotPassword",
			map[string]any{"ClientId": clientID, "Username": account, "SecretHash": accountSecretHash, "ConfirmationCode": "123456", "Password": password},
		},
		"encerrar as sessões": {
			func(p *Provider) error { return p.EndAllSessions(context.Background(), account) },
			"AdminUserGlobalSignOut",
			map[string]any{"UserPoolId": poolID, "Username": account},
		},
	}
	for name, test := range cases {
		t.Run(name, func(t *testing.T) {
			api := accepted("{}")

			if err := test.call(providerFor(t, api, time.Second)); err != nil {
				t.Fatalf("erro inesperado: %v", err)
			}
			if api.target != test.target || len(api.sent) != len(test.want) {
				t.Fatalf("esperava %s com %d campos, recebido %s com %d", test.target, len(test.want), api.target, len(api.sent))
			}
			for field, value := range test.want {
				if api.sent[field] != value {
					t.Fatalf("campo %s inesperado em %s", field, test.target)
				}
			}
		})
	}
}

type operation func(*Provider) error

func signIn(p *Provider) error {
	_, err := p.SignIn(context.Background(), account, password)
	return err
}

func replaceTemporary(p *Provider) error {
	_, err := p.ReplaceTemporaryPassword(context.Background(), core.PasswordStep{Username: account, Session: "sessao-1"}, password)
	return err
}

func sendCode(p *Provider) error { return p.SendResetCode(context.Background(), account) }

func resetPassword(p *Provider) error {
	return p.ResetPassword(context.Background(), account, "123456", password)
}

func endSessions(p *Provider) error { return p.EndAllSessions(context.Background(), account) }

func TestRecusaDoProvedorViraARecusaDoNucleo(t *testing.T) {
	cases := map[string]struct {
		call    operation
		code    string
		message string
		want    error
	}{
		"entrar: senha errada":            {signIn, "NotAuthorizedException", "Incorrect username or password.", core.ErrInvalidCredentials},
		"entrar: conta inexistente":       {signIn, "UserNotFoundException", "User does not exist.", core.ErrInvalidCredentials},
		"entrar: conta desativada":        {signIn, "NotAuthorizedException", "User is disabled.", core.ErrAccountInactive},
		"entrar: conta não confirmada":    {signIn, "UserNotConfirmedException", "User is not confirmed.", core.ErrAccountInactive},
		"entrar: temporária vencida":      {signIn, "NotAuthorizedException", "Temporary password has expired and must be reset by an administrator.", core.ErrTemporaryPasswordExpired},
		"entrar: senha a redefinir":       {signIn, "PasswordResetRequiredException", "Password reset required for the user", core.ErrPasswordResetRequired},
		"entrar: bloqueio por tentativas": {signIn, "NotAuthorizedException", "Password attempts exceeded", core.ErrTooManyAttempts},
		"entrar: falhas demais":           {signIn, "TooManyFailedAttemptsException", "x", core.ErrTooManyAttempts},
		"temporária: sessão vencida":      {replaceTemporary, "NotAuthorizedException", "Invalid session for the user, session is expired.", core.ErrPasswordStepExpired},
		"temporária: sessão usada":        {replaceTemporary, "CodeMismatchException", "Invalid session for the user, session can only be used once.", core.ErrPasswordStepExpired},
		"temporária: conta desativada":    {replaceTemporary, "NotAuthorizedException", "User is disabled.", core.ErrAccountInactive},
		"temporária: pedidos demais":      {replaceTemporary, "TooManyRequestsException", "x", core.ErrTooManyAttempts},
		"código: conta inexistente":       {sendCode, "UserNotFoundException", "Username/client id combination not found.", core.ErrUnknownAccount},
		"código: conta desativada":        {sendCode, "NotAuthorizedException", "User is disabled.", core.ErrAccountInactive},
		"código: senha ainda temporária":  {sendCode, "NotAuthorizedException", "User password cannot be reset in the current state.", core.ErrTemporaryPasswordPending},
		"código: sem e-mail confirmado":   {sendCode, "InvalidParameterException", "Cannot reset password for the user as there is no registered/verified email or phone_number", core.ErrResetCodeNotDeliverable},
		"código: pedidos demais":          {sendCode, "LimitExceededException", "Attempt limit exceeded, please try after some time.", core.ErrTooManyAttempts},
		"redefinir: código errado":        {resetPassword, "CodeMismatchException", "Invalid verification code provided, please try again.", core.ErrInvalidResetCode},
		"redefinir: código vencido":       {resetPassword, "ExpiredCodeException", "Invalid code provided, please request a code again.", core.ErrResetCodeExpired},
		"redefinir: conta inexistente":    {resetPassword, "UserNotFoundException", "User does not exist.", core.ErrInvalidResetCode},
		"redefinir: conta desativada":     {resetPassword, "NotAuthorizedException", "User is disabled.", core.ErrInvalidResetCode},
		"redefinir: tentativas demais":    {resetPassword, "LimitExceededException", "Attempt limit exceeded, please try after some time.", core.ErrTooManyAttempts},
	}
	for name, test := range cases {
		t.Run(name, func(t *testing.T) {
			err := test.call(providerFor(t, refused(test.code, test.message), 10*time.Second))

			if !errors.Is(err, test.want) {
				t.Fatalf("esperava %v, recebido %v", test.want, err)
			}
		})
	}
}

func TestSenhaRecusadaPeloProvedorViraErroDaRegra(t *testing.T) {
	calls := map[string]operation{"temporária": replaceTemporary, "recuperação": resetPassword}
	for name, call := range calls {
		for _, code := range []string{"InvalidPasswordException", "PasswordHistoryPolicyViolationException"} {
			t.Run(name+" "+code, func(t *testing.T) {
				err := call(providerFor(t, refused(code, "Password did not conform with policy"), time.Second))

				var rule *core.PasswordRuleError
				if !errors.As(err, &rule) || len(rule.Unmet) != 0 {
					t.Fatalf("esperava o erro da regra, sem itens, recebido %v", err)
				}
			})
		}
	}
}

func requireOnlyTheCode(t *testing.T, err error, code string) {
	t.Helper()
	if err == nil || !strings.Contains(err.Error(), code) {
		t.Fatalf("a falha deveria dizer o código %s, recebido %v", code, err)
	}
	if strings.Contains(err.Error(), account) || strings.Contains(err.Error(), password) {
		t.Fatalf("a falha não pode citar o que a pessoa digitou: %v", err)
	}
}

func requireNoRefusal(t *testing.T, err error) {
	t.Helper()
	refusals := []error{core.ErrInvalidCredentials, core.ErrInvalidResetCode, core.ErrPasswordStepExpired, core.ErrUnknownAccount}
	for _, refusal := range refusals {
		if errors.Is(err, refusal) {
			t.Fatalf("erro de configuração não é recusa de quem digitou: %v", err)
		}
	}
}

func TestFalhaInesperadaLevaSoOCodigoDaAPI(t *testing.T) {
	calls := map[string]operation{
		"entrar": signIn, "trocar temporária": replaceTemporary, "pedir código": sendCode,
		"redefinir": resetPassword, "encerrar sessões": endSessions,
	}
	failures := map[string]string{
		"AccessDeniedException":  "User ana@exemplo.com is not authorized",
		"NotAuthorizedException": "Unable to verify secret hash for client client-1 and ana@exemplo.com",
	}
	for name, call := range calls {
		for code, message := range failures {
			t.Run(name+" "+code, func(t *testing.T) {
				err := call(providerFor(t, refused(code, message), time.Second))

				requireOnlyTheCode(t, err, code)
				requireNoRefusal(t, err)
			})
		}
	}
}

func TestSoAsChamadasQuePodemRepetirTemRetentativa(t *testing.T) {
	cases := map[string]struct {
		call    operation
		retries bool
	}{
		"entrar":            {signIn, true},
		"encerrar sessões":  {endSessions, true},
		"trocar temporária": {replaceTemporary, false},
		"pedir código":      {sendCode, false},
		"redefinir":         {resetPassword, false},
	}
	for name, test := range cases {
		t.Run(name, func(t *testing.T) {
			api := &fakeAPI{status: http.StatusInternalServerError, body: `{"__type":"InternalErrorException"}`}

			err := test.call(providerFor(t, api, 10*time.Second))

			if err == nil {
				t.Fatal("a falha do provedor deveria voltar")
			}
			if (api.calls.Load() > 1) != test.retries {
				t.Fatalf("retentativa esperada: %v, chamadas feitas: %d", test.retries, api.calls.Load())
			}
		})
	}
}

func TestProvedorLentoRespeitaOPrazo(t *testing.T) {
	released := make(chan struct{})
	slow := http.HandlerFunc(func(_ http.ResponseWriter, r *http.Request) {
		select {
		case <-released:
		case <-r.Context().Done():
		}
	})
	provider := providerFor(t, slow, 50*time.Millisecond)
	t.Cleanup(func() { close(released) })

	err := signIn(provider)

	if !errors.Is(err, context.DeadlineExceeded) {
		t.Fatalf("esperava o prazo esgotado, recebido %v", err)
	}
}

func TestProvedorForaDoArDizPorQueNaoRespondeu(t *testing.T) {
	server := httptest.NewServer(http.NotFoundHandler())
	server.Close()
	client := cognitoidentityprovider.New(cognitoidentityprovider.Options{
		Region:       "us-east-1",
		BaseEndpoint: aws.String(server.URL),
		Credentials:  credentials.NewStaticCredentialsProvider("test", "test", ""),
		Retryer:      aws.NopRetryer{},
	})

	err := signIn(NewProvider(client, Config{UserPoolID: poolID, ClientID: clientID, ClientSecret: clientSecret, Timeout: time.Second}))

	if err == nil || !strings.Contains(err.Error(), "não chegou ao provedor") {
		t.Fatalf("esperava a falha de conexão, recebido %v", err)
	}
}

func TestPedidoCanceladoNaoViraRecusa(t *testing.T) {
	ctx, cancel := context.WithCancel(context.Background())
	cancel()

	_, err := providerFor(t, accepted(tokensBody), time.Second).SignIn(ctx, account, password)

	if !errors.Is(err, context.Canceled) {
		t.Fatalf("esperava o cancelamento, recebido %v", err)
	}
}

func TestRespostaIlegivelNaoLevaOConteudoParaOErro(t *testing.T) {
	api := accepted(`{"AuthenticationResult":{"AccessToken":"token-secreto"`)

	err := signIn(providerFor(t, api, time.Second))

	if err == nil || strings.Contains(err.Error(), "token-secreto") {
		t.Fatalf("o erro não pode levar o conteúdo da resposta: %v", err)
	}
}
