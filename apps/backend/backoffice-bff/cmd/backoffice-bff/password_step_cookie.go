package main

import (
	"encoding/base64"
	"encoding/json"
	"errors"
	"net/http"
	"strings"
	"time"

	"apps/backend/backoffice-bff/internal/core"
)

// WHY: a sessão do desafio pode ter até 4.096 caracteres na API do provedor, e o
// navegador recusa um cookie desse tamanho; o passo vai dividido nestes dois.
var passwordStepCookies = []string{"bo_password_step_1", "bo_password_step_2"}

const maxCookieValueLength = 3800

// NOTE: acompanha a validade da sessão do desafio no app client
// (`password_step_validity_minutes` do módulo cognito).
const passwordStepMaxAge = 10 * time.Minute

var errPasswordStepTooLong = errors.New("o passo da senha temporária não cabe nos cookies")

type passwordStepCookie struct {
	Username string `json:"u"`
	Session  string `json:"s"`
}

// WHY: SameSite=Strict, porque o passo só é usado pela tela do próprio painel,
// logo depois do login; nenhuma navegação vinda de fora precisa dele.
func (c cookies) setPasswordStep(w http.ResponseWriter, step core.PasswordStep) error {
	encoded, err := json.Marshal(passwordStepCookie{Username: step.Username, Session: step.Session})
	if err != nil {
		return err
	}
	value := base64.RawURLEncoding.EncodeToString(encoded)
	if len(value) > maxCookieValueLength*len(passwordStepCookies) {
		return errPasswordStepTooLong
	}
	for _, base := range passwordStepCookies {
		part := value[:min(len(value), maxCookieValueLength)]
		value = value[len(part):]
		if part == "" {
			c.clearStrict(w, base)
			continue
		}
		c.write(w, base, part, int(passwordStepMaxAge.Seconds()), http.SameSiteStrictMode)
	}
	return nil
}

// NOTE: cookie ausente ou ilegível vira o passo vazio, que o núcleo recusa.
func (c cookies) passwordStep(r *http.Request) core.PasswordStep {
	var value strings.Builder
	for _, base := range passwordStepCookies {
		value.WriteString(c.value(r, base))
	}
	decoded, err := base64.RawURLEncoding.DecodeString(value.String())
	if err != nil {
		return core.PasswordStep{}
	}
	var step passwordStepCookie
	if err := json.Unmarshal(decoded, &step); err != nil {
		return core.PasswordStep{}
	}
	return core.PasswordStep{Username: step.Username, Session: step.Session}
}

func (c cookies) clearPasswordStep(w http.ResponseWriter) {
	for _, base := range passwordStepCookies {
		c.clearStrict(w, base)
	}
}

func (c cookies) clearStrict(w http.ResponseWriter, base string) {
	c.write(w, base, "", -1, http.SameSiteStrictMode)
}
