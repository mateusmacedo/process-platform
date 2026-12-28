package core

import (
	"context"
	"errors"
	"fmt"
	"strings"
	"unicode"
	"unicode/utf8"
)

// NOTE: as recusas previstas do provedor. O que não é nenhuma delas é falha: a
// pessoa não fez nada de errado e o provedor precisa de investigação.
var (
	ErrInvalidCredentials       = errors.New("usuário ou senha incorretos")
	ErrAccountInactive          = errors.New("conta desativada")
	ErrTemporaryPasswordExpired = errors.New("senha temporária vencida")
	ErrPasswordResetRequired    = errors.New("a conta exige uma senha nova")
	ErrTooManyAttempts          = errors.New("tentativas demais")
	ErrPasswordStepExpired      = errors.New("o passo da senha temporária venceu ou já foi usado")
	ErrInvalidResetCode         = errors.New("código incorreto")
	ErrResetCodeExpired         = errors.New("código vencido")
	ErrInvalidAccessInput       = errors.New("dados de acesso inválidos")
)

// NOTE: os motivos de um pedido de código que não gera e-mail. A pessoa recebe a
// mesma resposta de quando ele é enviado; só o log os distingue.
var (
	ErrUnknownAccount           = errors.New("conta inexistente")
	ErrTemporaryPasswordPending = errors.New("a conta ainda está com a senha temporária")
	ErrResetCodeNotDeliverable  = errors.New("a conta não tem e-mail confirmado")
)

// PasswordProvider é o que o acesso por senha pede do provedor de identidade. A
// senha recusada pela regra dele volta como *PasswordRuleError.
type PasswordProvider interface {
	SignIn(ctx context.Context, username, password string) (PasswordSignIn, error)
	ReplaceTemporaryPassword(ctx context.Context, step PasswordStep, password string) (Tokens, error)
	SendResetCode(ctx context.Context, username string) error
	ResetPassword(ctx context.Context, username, code, password string) error
	EndAllSessions(ctx context.Context, username string) error
}

// PasswordSignIn é a resposta do provedor a uma senha certa: os tokens ou, com a
// senha temporária, o passo de definir a nova.
type PasswordSignIn struct {
	Tokens       Tokens
	PasswordStep *PasswordStep
}

// PasswordStep liga a troca da senha temporária a quem acabou de entrar com ela.
type PasswordStep struct {
	Username string
	Session  string
}

type SignInRequest struct {
	Account  string
	Password string
	ReturnTo string
}

// SignInResult traz o login completo ou, com a senha temporária, só o passo de
// definir a nova.
type SignInResult struct {
	Login        LoginResult
	PasswordStep *PasswordStep
}

type TemporaryPasswordReplacement struct {
	Step     PasswordStep
	Password string
	ReturnTo string
}

type PasswordReset struct {
	Account  string
	Code     string
	Password string
}

// WHY: a senha já trocou quando o encerramento das outras sessões falha; ele
// volta em EndSessionsError para o entrypoint registrar e avisar a pessoa.
type PasswordResetResult struct {
	EndSessionsError error
}

// AccountAccess é a entrada por senha e a troca dela, pela tela do painel.
type AccountAccess struct {
	passwords   PasswordProvider
	emailDomain string
	rule        PasswordRule
}

func NewAccountAccess(passwords PasswordProvider, emailDomain string, rule PasswordRule) *AccountAccess {
	return &AccountAccess{passwords: passwords, emailDomain: emailDomain, rule: rule}
}

func (a *AccountAccess) SignIn(ctx context.Context, request SignInRequest) (SignInResult, error) {
	username, err := a.username(request.Account)
	if errors.Is(err, ErrUnknownAccount) {
		return SignInResult{}, ErrInvalidCredentials
	}
	if err != nil {
		return SignInResult{}, err
	}
	if request.Password == "" {
		return SignInResult{}, ErrInvalidAccessInput
	}

	answer, err := a.passwords.SignIn(ctx, username, request.Password)
	if err != nil {
		return SignInResult{}, fmt.Errorf("entrar com a senha: %w", err)
	}
	if answer.PasswordStep != nil {
		return SignInResult{PasswordStep: answer.PasswordStep}, nil
	}
	return SignInResult{Login: LoginResult{Tokens: answer.Tokens, ReturnTo: safeReturnTo(request.ReturnTo)}}, nil
}

func (a *AccountAccess) ReplaceTemporaryPassword(ctx context.Context, replacement TemporaryPasswordReplacement) (LoginResult, error) {
	if replacement.Step.Username == "" || replacement.Step.Session == "" {
		return LoginResult{}, ErrPasswordStepExpired
	}
	if err := a.checkRule(replacement.Password); err != nil {
		return LoginResult{}, err
	}
	tokens, err := a.passwords.ReplaceTemporaryPassword(ctx, replacement.Step, replacement.Password)
	if err != nil {
		return LoginResult{}, fmt.Errorf("trocar a senha temporária: %w", err)
	}
	return LoginResult{Tokens: tokens, ReturnTo: safeReturnTo(replacement.ReturnTo)}, nil
}

// RequestResetCode pede o código de recuperação. A recusa volta para o
// entrypoint registrar, e não para dizer à pessoa que a conta existe.
func (a *AccountAccess) RequestResetCode(ctx context.Context, account string) error {
	username, err := a.username(account)
	if err != nil {
		return err
	}
	if err := a.passwords.SendResetCode(ctx, username); err != nil {
		return fmt.Errorf("pedir o código: %w", err)
	}
	return nil
}

// ResetPassword define a senha nova com o código e encerra as sessões abertas.
//
// WHY: a troca segue até o fim mesmo que o navegador desista do pedido; parar no
// meio deixaria a senha trocada e as sessões de quem a sabia ainda abertas.
func (a *AccountAccess) ResetPassword(ctx context.Context, reset PasswordReset) (PasswordResetResult, error) {
	username, err := a.username(reset.Account)
	if errors.Is(err, ErrUnknownAccount) {
		return PasswordResetResult{}, ErrInvalidResetCode
	}
	if err != nil {
		return PasswordResetResult{}, err
	}
	code := withoutSpaces(reset.Code)
	if code == "" {
		return PasswordResetResult{}, ErrInvalidAccessInput
	}
	if err := a.checkRule(reset.Password); err != nil {
		return PasswordResetResult{}, err
	}

	untilDone := context.WithoutCancel(ctx)
	if err := a.passwords.ResetPassword(untilDone, username, code, reset.Password); err != nil {
		return PasswordResetResult{}, fmt.Errorf("definir a senha nova: %w", err)
	}
	return PasswordResetResult{EndSessionsError: a.passwords.EndAllSessions(untilDone, username)}, nil
}

func (a *AccountAccess) Rule() PasswordRule { return a.rule }

// WHY: o provedor gasta o código quando recusa a senha; conferir antes deixa a
// pessoa tentar outra com o mesmo código.
func (a *AccountAccess) checkRule(password string) error {
	if unmet := a.rule.Unmet(password); len(unmet) > 0 {
		return &PasswordRuleError{Unmet: unmet, MinLength: a.rule.MinLength}
	}
	return nil
}

// NOTE: o limite do nome de usuário no provedor.
const maxUsernameLength = 128

// username completa o nome da conta com o domínio do ambiente. O nome que o
// provedor nem aceita como usuário é o de uma conta que não existe.
func (a *AccountAccess) username(account string) (string, error) {
	username := strings.TrimSpace(account)
	if username == "" {
		return "", ErrInvalidAccessInput
	}
	if !strings.Contains(username, "@") {
		username += "@" + a.emailDomain
	}
	if utf8.RuneCountInString(username) > maxUsernameLength || strings.ContainsFunc(username, isSpaceOrControl) {
		return "", ErrUnknownAccount
	}
	return username, nil
}

func isSpaceOrControl(char rune) bool {
	return unicode.IsSpace(char) || unicode.IsControl(char)
}

func withoutSpaces(text string) string {
	return strings.Join(strings.Fields(text), "")
}
