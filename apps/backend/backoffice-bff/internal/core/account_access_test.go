package core

import (
	"context"
	"errors"
	"slices"
	"strings"
	"testing"
	"time"
)

const (
	accountDomain = "process-platform.local"
	goodPassword  = "Senha123"
)

var errProviderOffline = errors.New("provedor fora do ar")

type fakePasswords struct {
	signIn         PasswordSignIn
	tokens         Tokens
	err            error
	endSessionsErr error
	calls          []string
	username       string
	code           string
	step           PasswordStep
	contexts       []context.Context
}

func (f *fakePasswords) record(ctx context.Context, call, username string) {
	f.calls = append(f.calls, call)
	f.username = username
	f.contexts = append(f.contexts, ctx)
}

func (f *fakePasswords) SignIn(ctx context.Context, username, _ string) (PasswordSignIn, error) {
	f.record(ctx, "entrar", username)
	return f.signIn, f.err
}

func (f *fakePasswords) ReplaceTemporaryPassword(ctx context.Context, step PasswordStep, _ string) (Tokens, error) {
	f.record(ctx, "trocar temporária", step.Username)
	f.step = step
	return f.tokens, f.err
}

func (f *fakePasswords) SendResetCode(ctx context.Context, username string) error {
	f.record(ctx, "pedir código", username)
	return f.err
}

func (f *fakePasswords) ResetPassword(ctx context.Context, username, code, _ string) error {
	f.record(ctx, "definir senha", username)
	f.code = code
	return f.err
}

func (f *fakePasswords) EndAllSessions(ctx context.Context, username string) error {
	f.record(ctx, "encerrar sessões", username)
	return f.endSessionsErr
}

func accessWith(passwords *fakePasswords) *AccountAccess {
	return NewAccountAccess(passwords, accountDomain, platformRule())
}

func TestSignInCompletaONomeDaContaComODominio(t *testing.T) {
	cases := map[string]struct{ account, want string }{
		"nome da conta":         {"admin", "admin@process-platform.local"},
		"e-mail inteiro":        {"ana@exemplo.com", "ana@exemplo.com"},
		"espaços em volta":      {"  admin ", "admin@process-platform.local"},
		"maiúsculas mantidas":   {"Admin", "Admin@process-platform.local"},
		"e-mail com subdomínio": {"ana@sub.exemplo.com", "ana@sub.exemplo.com"},
	}
	for name, test := range cases {
		t.Run(name, func(t *testing.T) {
			passwords := &fakePasswords{}

			_, err := accessWith(passwords).SignIn(context.Background(), SignInRequest{Account: test.account, Password: "x"})

			if err != nil || passwords.username != test.want {
				t.Fatalf("esperava %q, recebido %q, erro %v", test.want, passwords.username, err)
			}
		})
	}
}

func TestSignInAbreASessaoEVoltaSoParaOPainel(t *testing.T) {
	cases := map[string]string{
		"/quadros?tipo=1":  "/quadros?tipo=1",
		"https://fora.com": "/",
		"//fora.com":       "/",
		"":                 "/",
	}
	for returnTo, want := range cases {
		t.Run(returnTo, func(t *testing.T) {
			tokens := Tokens{AccessToken: "a", IDToken: "i", RefreshToken: "r", ExpiresIn: time.Hour}
			access := accessWith(&fakePasswords{signIn: PasswordSignIn{Tokens: tokens}})

			result, err := access.SignIn(context.Background(), SignInRequest{Account: "admin", Password: "x", ReturnTo: returnTo})

			if err != nil || result.Login.Tokens != tokens || result.Login.ReturnTo != want || result.PasswordStep != nil {
				t.Fatalf("resultado inesperado: %+v, erro %v", result, err)
			}
		})
	}
}

func TestSignInComSenhaTemporariaPedeASenhaNova(t *testing.T) {
	step := PasswordStep{Username: "id-1", Session: "sessao"}
	access := accessWith(&fakePasswords{signIn: PasswordSignIn{PasswordStep: &step}})

	result, err := access.SignIn(context.Background(), SignInRequest{Account: "ana", Password: "x"})

	if err != nil || result.PasswordStep == nil || *result.PasswordStep != step {
		t.Fatalf("esperava o passo da senha nova, recebido %+v, erro %v", result, err)
	}
}

func TestSignInRecusaSemChamarOProvedor(t *testing.T) {
	cases := map[string]struct {
		request SignInRequest
		want    error
	}{
		"sem conta":               {SignInRequest{Account: "  ", Password: "x"}, ErrInvalidAccessInput},
		"sem senha":               {SignInRequest{Account: "admin"}, ErrInvalidAccessInput},
		"conta com espaço":        {SignInRequest{Account: "ana maria", Password: "x"}, ErrInvalidCredentials},
		"conta com controle":      {SignInRequest{Account: "ana\x00", Password: "x"}, ErrInvalidCredentials},
		"conta longa demais":      {SignInRequest{Account: strings.Repeat("a", 129), Password: "x"}, ErrInvalidCredentials},
		"domínio passa do limite": {SignInRequest{Account: strings.Repeat("a", 110), Password: "x"}, ErrInvalidCredentials},
	}
	for name, test := range cases {
		t.Run(name, func(t *testing.T) {
			passwords := &fakePasswords{}

			_, err := accessWith(passwords).SignIn(context.Background(), test.request)

			if !errors.Is(err, test.want) || len(passwords.calls) != 0 {
				t.Fatalf("esperava %v sem chamada, recebido %v e %v", test.want, err, passwords.calls)
			}
		})
	}
}

func TestSignInPreservaARecusaDoProvedor(t *testing.T) {
	_, err := accessWith(&fakePasswords{err: ErrAccountInactive}).SignIn(context.Background(), SignInRequest{Account: "ana", Password: "x"})

	if !errors.Is(err, ErrAccountInactive) {
		t.Fatalf("a recusa do provedor deveria chegar inteira, recebido %v", err)
	}
}

func TestReplaceTemporaryPasswordTrocaEAbreASessao(t *testing.T) {
	passwords := &fakePasswords{tokens: Tokens{AccessToken: "a"}}
	step := PasswordStep{Username: "id-1", Session: "sessao"}

	login, err := accessWith(passwords).ReplaceTemporaryPassword(context.Background(),
		TemporaryPasswordReplacement{Step: step, Password: goodPassword, ReturnTo: "/quadros"})

	if err != nil || login.Tokens.AccessToken != "a" || login.ReturnTo != "/quadros" || passwords.step != step {
		t.Fatalf("troca inesperada: %+v, passo %+v, erro %v", login, passwords.step, err)
	}
}

func TestReplaceTemporaryPasswordRecusa(t *testing.T) {
	step := PasswordStep{Username: "id-1", Session: "sessao"}
	cases := map[string]struct {
		replacement TemporaryPasswordReplacement
		providerErr error
		want        error
		calls       int
	}{
		"sem passo":            {TemporaryPasswordReplacement{Password: goodPassword}, nil, ErrPasswordStepExpired, 0},
		"passo sem sessão":     {TemporaryPasswordReplacement{Step: PasswordStep{Username: "id-1"}, Password: goodPassword}, nil, ErrPasswordStepExpired, 0},
		"provedor diz vencido": {TemporaryPasswordReplacement{Step: step, Password: goodPassword}, ErrPasswordStepExpired, ErrPasswordStepExpired, 1},
	}
	for name, test := range cases {
		t.Run(name, func(t *testing.T) {
			passwords := &fakePasswords{err: test.providerErr}

			_, err := accessWith(passwords).ReplaceTemporaryPassword(context.Background(), test.replacement)

			if !errors.Is(err, test.want) || len(passwords.calls) != test.calls {
				t.Fatalf("esperava %v com %d chamada, recebido %v e %v", test.want, test.calls, err, passwords.calls)
			}
		})
	}
}

func TestSenhaForaDaRegraNaoGastaOPassoNemOCodigo(t *testing.T) {
	passwords := &fakePasswords{}
	access := accessWith(passwords)
	attempts := map[string]func() error{
		"senha temporária": func() error {
			_, err := access.ReplaceTemporaryPassword(context.Background(),
				TemporaryPasswordReplacement{Step: PasswordStep{Username: "id-1", Session: "s"}, Password: "curta"})
			return err
		},
		"recuperação": func() error {
			_, err := access.ResetPassword(context.Background(), PasswordReset{Account: "ana", Code: "123456", Password: "curta"})
			return err
		},
	}
	for name, attempt := range attempts {
		t.Run(name, func(t *testing.T) {
			err := attempt()

			var rule *PasswordRuleError
			if !errors.As(err, &rule) || rule.MinLength != 8 || !slices.Contains(rule.Unmet, RequiresNumber) {
				t.Fatalf("esperava o que falta na senha, recebido %v", err)
			}
			if len(passwords.calls) != 0 {
				t.Fatalf("o provedor não deveria ser chamado: %v", passwords.calls)
			}
		})
	}
}

func TestRequestResetCode(t *testing.T) {
	cases := map[string]struct {
		account     string
		providerErr error
		want        error
		calls       int
	}{
		"conta existente":        {"ana", nil, nil, 1},
		"conta inexistente":      {"ana", ErrUnknownAccount, ErrUnknownAccount, 1},
		"provedor fora do ar":    {"ana", errProviderOffline, errProviderOffline, 1},
		"conta vazia":            {" ", nil, ErrInvalidAccessInput, 0},
		"conta que não pode ser": {"ana maria", nil, ErrUnknownAccount, 0},
	}
	for name, test := range cases {
		t.Run(name, func(t *testing.T) {
			passwords := &fakePasswords{err: test.providerErr}

			err := accessWith(passwords).RequestResetCode(context.Background(), test.account)

			if !errors.Is(err, test.want) || len(passwords.calls) != test.calls {
				t.Fatalf("esperava %v com %d chamada, recebido %v e %v", test.want, test.calls, err, passwords.calls)
			}
		})
	}
}

func TestResetPasswordTrocaEEncerraAsSessoes(t *testing.T) {
	passwords := &fakePasswords{}

	result, err := accessWith(passwords).ResetPassword(context.Background(),
		PasswordReset{Account: "ana", Code: " 123 456 ", Password: goodPassword})

	if err != nil || result.EndSessionsError != nil {
		t.Fatalf("troca inesperada: %+v, erro %v", result, err)
	}
	if !slices.Equal(passwords.calls, []string{"definir senha", "encerrar sessões"}) {
		t.Fatalf("a senha troca antes de encerrar as sessões: %v", passwords.calls)
	}
	if passwords.code != "123456" || passwords.username != "ana@process-platform.local" {
		t.Fatalf("código %q e conta %q inesperados", passwords.code, passwords.username)
	}
}

func TestResetPasswordContaQueAsSessoesNaoEncerraram(t *testing.T) {
	result, err := accessWith(&fakePasswords{endSessionsErr: errProviderOffline}).ResetPassword(context.Background(),
		PasswordReset{Account: "ana", Code: "123456", Password: goodPassword})

	if err != nil || !errors.Is(result.EndSessionsError, errProviderOffline) {
		t.Fatalf("a senha trocou e só as sessões falharam; recebido %+v, erro %v", result, err)
	}
}

func TestResetPasswordNaoParaNoMeioQuandoONavegadorDesiste(t *testing.T) {
	passwords := &fakePasswords{}
	ctx, cancel := context.WithCancel(context.Background())
	cancel()

	if _, err := accessWith(passwords).ResetPassword(ctx, PasswordReset{Account: "ana", Code: "1", Password: goodPassword}); err != nil {
		t.Fatalf("erro inesperado: %v", err)
	}
	for index, used := range passwords.contexts {
		if used.Err() != nil {
			t.Fatalf("a chamada %q não pode seguir o cancelamento do pedido", passwords.calls[index])
		}
	}
}

func TestResetPasswordRecusa(t *testing.T) {
	cases := map[string]struct {
		reset       PasswordReset
		providerErr error
		want        error
		calls       int
	}{
		"sem conta":              {PasswordReset{Code: "1", Password: goodPassword}, nil, ErrInvalidAccessInput, 0},
		"código só com espaço":   {PasswordReset{Account: "ana", Code: "  ", Password: goodPassword}, nil, ErrInvalidAccessInput, 0},
		"conta que não pode ser": {PasswordReset{Account: "ana maria", Code: "1", Password: goodPassword}, nil, ErrInvalidResetCode, 0},
		"código errado":          {PasswordReset{Account: "ana", Code: "1", Password: goodPassword}, ErrInvalidResetCode, ErrInvalidResetCode, 1},
		"código vencido":         {PasswordReset{Account: "ana", Code: "1", Password: goodPassword}, ErrResetCodeExpired, ErrResetCodeExpired, 1},
	}
	for name, test := range cases {
		t.Run(name, func(t *testing.T) {
			passwords := &fakePasswords{err: test.providerErr}

			_, err := accessWith(passwords).ResetPassword(context.Background(), test.reset)

			if !errors.Is(err, test.want) || len(passwords.calls) != test.calls {
				t.Fatalf("esperava %v com %d chamada, recebido %v e %v", test.want, test.calls, err, passwords.calls)
			}
		})
	}
}

func TestRuleDevolveARegraConfigurada(t *testing.T) {
	if got := accessWith(&fakePasswords{}).Rule(); got != platformRule() {
		t.Fatalf("regra inesperada: %+v", got)
	}
}
