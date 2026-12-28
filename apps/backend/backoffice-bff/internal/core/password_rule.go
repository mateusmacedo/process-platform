package core

import (
	"strings"
	"unicode/utf8"
)

// PasswordRule é o que o provedor cobra de uma senha nova.
type PasswordRule struct {
	MinLength int
	Lowercase bool
	Uppercase bool
	Number    bool
	Symbol    bool
}

// PasswordRequirement é um item da regra que a senha não atendeu.
type PasswordRequirement string

const (
	RequiresMinLength   PasswordRequirement = "min_length"
	RequiresLowercase   PasswordRequirement = "lowercase"
	RequiresUppercase   PasswordRequirement = "uppercase"
	RequiresNumber      PasswordRequirement = "number"
	RequiresSymbol      PasswordRequirement = "symbol"
	RequiresNoEdgeSpace PasswordRequirement = "no_edge_space"
)

// WHY: as classes são as do provedor, que só conta letras e números ASCII e esta
// lista de símbolos. Com as classes do Unicode, "É" passaria aqui como maiúscula
// e o provedor recusaria a senha.
const (
	lowercaseLetters = "abcdefghijklmnopqrstuvwxyz"
	uppercaseLetters = "ABCDEFGHIJKLMNOPQRSTUVWXYZ"
	digits           = "0123456789"
	symbols          = "^$*.[]{}()?-\"!@#%&/\\,><':;|_~`=+ "
)

// Unmet devolve o que falta na senha, na ordem em que a regra é escrita na tela.
func (r PasswordRule) Unmet(password string) []PasswordRequirement {
	checks := []struct {
		requirement PasswordRequirement
		met         bool
	}{
		{RequiresMinLength, utf8.RuneCountInString(password) >= r.MinLength},
		{RequiresLowercase, !r.Lowercase || strings.ContainsAny(password, lowercaseLetters)},
		{RequiresUppercase, !r.Uppercase || strings.ContainsAny(password, uppercaseLetters)},
		{RequiresNumber, !r.Number || strings.ContainsAny(password, digits)},
		{RequiresSymbol, !r.Symbol || strings.ContainsAny(password, symbols)},
		{RequiresNoEdgeSpace, strings.TrimSpace(password) == password},
	}
	var unmet []PasswordRequirement
	for _, check := range checks {
		if !check.met {
			unmet = append(unmet, check.requirement)
		}
	}
	return unmet
}

// PasswordRuleError é a senha nova recusada pela regra. Sem itens, quem recusou
// foi o provedor, que não diz o que falta.
type PasswordRuleError struct {
	Unmet     []PasswordRequirement
	MinLength int
}

func (e *PasswordRuleError) Error() string {
	return "a senha nova não atende à regra do provedor"
}
