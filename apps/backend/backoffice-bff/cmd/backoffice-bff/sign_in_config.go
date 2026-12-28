package main

import (
	"fmt"
	"slices"
	"strconv"
	"strings"

	"apps/backend/backoffice-bff/internal/core"
)

const (
	envSignInMode         = "SIGN_IN_MODE"
	envUserPoolID         = "COGNITO_USER_POOL_ID"
	envAccountEmailDomain = "ACCOUNT_EMAIL_DOMAIN"
	envPasswordMinLength  = "PASSWORD_MIN_LENGTH"
	envPasswordCharacters = "PASSWORD_REQUIRED_CHARACTERS"
)

// NOTE: os limites que o provedor aceita para o tamanho mínimo da senha.
const (
	shortestPasswordMinLength = 6
	longestPasswordMinLength  = 99
)

// signInConfig é o login por senha: por onde se entra, em que user pool, o
// domínio que completa o nome da conta e a regra da senha.
type signInConfig struct {
	mode         signInMode
	userPoolID   string
	emailDomain  string
	passwordRule core.PasswordRule
}

func (e *environmentReader) signIn() signInConfig {
	return signInConfig{
		mode:         e.signInMode(),
		userPoolID:   e.required(envUserPoolID),
		emailDomain:  e.emailDomain(),
		passwordRule: e.passwordRule(),
	}
}

// WHY: sem a variável, vale a tela do painel; a página do provedor é a volta
// atrás, ligada de propósito.
func (e *environmentReader) signInMode() signInMode {
	switch mode := signInMode(e.value(envSignInMode)); mode {
	case "":
		return signInByPanel
	case signInByPanel, signInByProvider:
		return mode
	default:
		e.problems = append(e.problems, fmt.Errorf("%s precisa ser %s ou %s", envSignInMode, signInByPanel, signInByProvider))
		return signInByPanel
	}
}

func (e *environmentReader) emailDomain() string {
	domain := e.required(envAccountEmailDomain)
	if strings.Contains(domain, "@") {
		e.problems = append(e.problems, fmt.Errorf("%s é só o domínio, sem @", envAccountEmailDomain))
	}
	return domain
}

func (e *environmentReader) passwordRule() core.PasswordRule {
	characters := e.passwordCharacters()
	return core.PasswordRule{
		MinLength: e.passwordMinLength(),
		Lowercase: slices.Contains(characters, core.RequiresLowercase),
		Uppercase: slices.Contains(characters, core.RequiresUppercase),
		Number:    slices.Contains(characters, core.RequiresNumber),
		Symbol:    slices.Contains(characters, core.RequiresSymbol),
	}
}

func (e *environmentReader) passwordMinLength() int {
	raw := e.required(envPasswordMinLength)
	if raw == "" {
		return 0
	}
	length, err := strconv.Atoi(raw)
	if err != nil || length < shortestPasswordMinLength || length > longestPasswordMinLength {
		e.problems = append(e.problems, fmt.Errorf("%s precisa ser um número de %d a %d", envPasswordMinLength, shortestPasswordMinLength, longestPasswordMinLength))
	}
	return length
}

var passwordCharacterTypes = []core.PasswordRequirement{
	core.RequiresLowercase, core.RequiresUppercase, core.RequiresNumber, core.RequiresSymbol,
}

func (e *environmentReader) passwordCharacters() []core.PasswordRequirement {
	raw := e.required(envPasswordCharacters)
	if raw == "" {
		return nil
	}
	var characters []core.PasswordRequirement
	for name := range strings.SplitSeq(raw, ",") {
		character := core.PasswordRequirement(strings.TrimSpace(name))
		if !slices.Contains(passwordCharacterTypes, character) {
			e.problems = append(e.problems, fmt.Errorf("%s só aceita %v", envPasswordCharacters, passwordCharacterTypes))
			return nil
		}
		characters = append(characters, character)
	}
	return characters
}
