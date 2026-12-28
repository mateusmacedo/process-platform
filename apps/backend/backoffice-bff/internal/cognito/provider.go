// Package cognito fala com o Cognito pela API do user pool: a entrada por senha,
// a troca dela, a renovação e o fim da sessão.
package cognito

import (
	"context"
	"crypto/hmac"
	"crypto/sha256"
	"encoding/base64"
	"errors"
	"fmt"
	"time"

	"github.com/aws/aws-sdk-go-v2/aws"
	"github.com/aws/aws-sdk-go-v2/service/cognitoidentityprovider"
	"github.com/aws/aws-sdk-go-v2/service/cognitoidentityprovider/types"

	"apps/backend/backoffice-bff/internal/core"
)

// NOTE: os nomes que a API dá aos parâmetros do login e do desafio.
const (
	paramUsername    = "USERNAME"
	paramPassword    = "PASSWORD"
	paramNewPassword = "NEW_PASSWORD"
	paramSecretHash  = "SECRET_HASH"
	paramUserID      = "USER_ID_FOR_SRP"
)

// Config identifica o user pool e o app client confidencial. O prazo vale para
// cada operação, com as retentativas dela.
type Config struct {
	UserPoolID   string
	ClientID     string
	ClientSecret string
	Timeout      time.Duration
}

type Provider struct {
	api    *cognitoidentityprovider.Client
	config Config
}

func NewProvider(api *cognitoidentityprovider.Client, config Config) *Provider {
	return &Provider{api: api, config: config}
}

func (p *Provider) SignIn(ctx context.Context, username, password string) (core.PasswordSignIn, error) {
	ctx, cancel := context.WithTimeout(ctx, p.config.Timeout)
	defer cancel()

	output, err := p.api.AdminInitiateAuth(ctx, &cognitoidentityprovider.AdminInitiateAuthInput{
		UserPoolId: &p.config.UserPoolID,
		ClientId:   &p.config.ClientID,
		AuthFlow:   types.AuthFlowTypeAdminUserPasswordAuth,
		AuthParameters: map[string]string{
			paramUsername:   username,
			paramPassword:   password,
			paramSecretHash: p.secretHash(username),
		},
	})
	if err != nil {
		return core.PasswordSignIn{}, signInError(err)
	}
	if output.ChallengeName == types.ChallengeNameTypeNewPasswordRequired {
		return core.PasswordSignIn{PasswordStep: passwordStep(output, username)}, nil
	}
	tokens, err := tokensFrom(output.AuthenticationResult, output.ChallengeName)
	return core.PasswordSignIn{Tokens: tokens}, err
}

// WHY: o desafio só aceita o nome de usuário do pool, e a pessoa entrou com o
// e-mail, que é um apelido dele; a resposta do login traz o nome certo.
func passwordStep(output *cognitoidentityprovider.AdminInitiateAuthOutput, typedUsername string) *core.PasswordStep {
	username := output.ChallengeParameters[paramUserID]
	if username == "" {
		username = typedUsername
	}
	return &core.PasswordStep{Username: username, Session: aws.ToString(output.Session)}
}

func (p *Provider) ReplaceTemporaryPassword(ctx context.Context, step core.PasswordStep, password string) (core.Tokens, error) {
	ctx, cancel := context.WithTimeout(ctx, p.config.Timeout)
	defer cancel()

	output, err := p.api.AdminRespondToAuthChallenge(ctx, &cognitoidentityprovider.AdminRespondToAuthChallengeInput{
		UserPoolId:    &p.config.UserPoolID,
		ClientId:      &p.config.ClientID,
		ChallengeName: types.ChallengeNameTypeNewPasswordRequired,
		Session:       &step.Session,
		ChallengeResponses: map[string]string{
			paramUsername:    step.Username,
			paramNewPassword: password,
			paramSecretHash:  p.secretHash(step.Username),
		},
	}, withoutRetry)
	if err != nil {
		return core.Tokens{}, passwordStepError(err)
	}
	return tokensFrom(output.AuthenticationResult, output.ChallengeName)
}

func (p *Provider) SendResetCode(ctx context.Context, username string) error {
	ctx, cancel := context.WithTimeout(ctx, p.config.Timeout)
	defer cancel()

	secretHash := p.secretHash(username)
	_, err := p.api.ForgotPassword(ctx, &cognitoidentityprovider.ForgotPasswordInput{
		ClientId:   &p.config.ClientID,
		Username:   &username,
		SecretHash: &secretHash,
	}, withoutRetry)
	return resetCodeError(err)
}

func (p *Provider) ResetPassword(ctx context.Context, username, code, password string) error {
	ctx, cancel := context.WithTimeout(ctx, p.config.Timeout)
	defer cancel()

	secretHash := p.secretHash(username)
	_, err := p.api.ConfirmForgotPassword(ctx, &cognitoidentityprovider.ConfirmForgotPasswordInput{
		ClientId:         &p.config.ClientID,
		Username:         &username,
		ConfirmationCode: &code,
		Password:         &password,
		SecretHash:       &secretHash,
	}, withoutRetry)
	return passwordResetError(err)
}

func (p *Provider) EndAllSessions(ctx context.Context, username string) error {
	ctx, cancel := context.WithTimeout(ctx, p.config.Timeout)
	defer cancel()

	_, err := p.api.AdminUserGlobalSignOut(ctx, &cognitoidentityprovider.AdminUserGlobalSignOutInput{
		UserPoolId: &p.config.UserPoolID,
		Username:   &username,
	})
	return endSessionsError(err)
}

// WHY: com a rotação do refresh token desligada no app client, renovar não
// invalida o token usado, e por isso a chamada pode repetir.
func (p *Provider) Refresh(ctx context.Context, refreshToken string) (core.Tokens, error) {
	ctx, cancel := context.WithTimeout(ctx, p.config.Timeout)
	defer cancel()

	output, err := p.api.GetTokensFromRefreshToken(ctx, &cognitoidentityprovider.GetTokensFromRefreshTokenInput{
		ClientId:     &p.config.ClientID,
		ClientSecret: &p.config.ClientSecret,
		RefreshToken: &refreshToken,
	})
	if err != nil {
		return core.Tokens{}, renewalError(err)
	}
	if output.AuthenticationResult == nil {
		return core.Tokens{}, errors.New("GetTokensFromRefreshToken respondeu sem tokens")
	}
	return tokensFrom(output.AuthenticationResult, "")
}

// WHY: revogar de novo um token já revogado não muda o resultado, e por isso a
// chamada pode repetir.
func (p *Provider) Revoke(ctx context.Context, refreshToken string) error {
	ctx, cancel := context.WithTimeout(ctx, p.config.Timeout)
	defer cancel()

	_, err := p.api.RevokeToken(ctx, &cognitoidentityprovider.RevokeTokenInput{
		ClientId:     &p.config.ClientID,
		ClientSecret: &p.config.ClientSecret,
		Token:        &refreshToken,
	})
	return revocationError(err)
}

// WHY: a troca de senha e o pedido de código não podem repetir: com a primeira
// resposta perdida, a segunda chamada recusaria um código ou um passo que deu
// certo, ou mandaria outro e-mail.
func withoutRetry(options *cognitoidentityprovider.Options) {
	options.Retryer = aws.NopRetryer{}
}

// secretHash prova ao Cognito que quem chama guarda o segredo do app client.
func (p *Provider) secretHash(username string) string {
	mac := hmac.New(sha256.New, []byte(p.config.ClientSecret))
	mac.Write([]byte(username + p.config.ClientID))
	return base64.StdEncoding.EncodeToString(mac.Sum(nil))
}

func tokensFrom(result *types.AuthenticationResultType, challenge types.ChallengeNameType) (core.Tokens, error) {
	if result == nil {
		return core.Tokens{}, fmt.Errorf("o provedor pediu um passo que o painel não atende: %q", challenge)
	}
	return core.Tokens{
		AccessToken:  aws.ToString(result.AccessToken),
		RefreshToken: aws.ToString(result.RefreshToken),
		IDToken:      aws.ToString(result.IdToken),
		ExpiresIn:    time.Duration(result.ExpiresIn) * time.Second,
	}, nil
}
