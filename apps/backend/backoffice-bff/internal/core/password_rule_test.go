package core

import (
	"slices"
	"strings"
	"testing"
)

func platformRule() PasswordRule {
	return PasswordRule{MinLength: 8, Lowercase: true, Uppercase: true, Number: true}
}

func TestPasswordRuleDizOQueFaltaNaSenha(t *testing.T) {
	withSymbol := platformRule()
	withSymbol.Symbol = true
	cases := map[string]struct {
		rule     PasswordRule
		password string
		want     []PasswordRequirement
	}{
		"atende a tudo":             {platformRule(), "Senha123", nil},
		"curta":                     {platformRule(), "Senh123", []PasswordRequirement{RequiresMinLength}},
		"sem minúscula":             {platformRule(), "SENHA123", []PasswordRequirement{RequiresLowercase}},
		"sem maiúscula":             {platformRule(), "senha123", []PasswordRequirement{RequiresUppercase}},
		"sem número":                {platformRule(), "SenhaSenha", []PasswordRequirement{RequiresNumber}},
		"vazia":                     {platformRule(), "", []PasswordRequirement{RequiresMinLength, RequiresLowercase, RequiresUppercase, RequiresNumber}},
		"maiúscula só com acento":   {platformRule(), "Énorme123", []PasswordRequirement{RequiresUppercase}},
		"acento conta por letra":    {platformRule(), "Saé1234", []PasswordRequirement{RequiresMinLength}},
		"espaço no fim":             {platformRule(), "Senha123 ", []PasswordRequirement{RequiresNoEdgeSpace}},
		"espaço no meio":            {platformRule(), "Senha 123", nil},
		"símbolo pedido e ausente":  {withSymbol, "Senha123", []PasswordRequirement{RequiresSymbol}},
		"símbolo pedido e presente": {withSymbol, "Senha_123", nil},
		"sem classe nenhuma pedida": {PasswordRule{MinLength: 6}, "aaaaaa", nil},
	}
	for name, test := range cases {
		t.Run(name, func(t *testing.T) {
			if got := test.rule.Unmet(test.password); !slices.Equal(got, test.want) {
				t.Fatalf("esperava %v, recebido %v", test.want, got)
			}
		})
	}
}

func TestPasswordRuleErrorNaoRepeteASenha(t *testing.T) {
	err := &PasswordRuleError{Unmet: platformRule().Unmet("segredo")}

	if strings.Contains(err.Error(), "segredo") {
		t.Fatalf("o erro não pode citar a senha: %v", err)
	}
}
