package main

import (
	"net/http"
	"time"

	"apps/backend/backoffice-bff/internal/core"
)

const (
	accessCookie  = "bo_access"
	idCookie      = "bo_id"
	refreshCookie = "bo_refresh"
)

// WHY: o prefixo __Host- faz o navegador recusar o cookie sem Secure, com
// Domain ou fora de Path=/; um subdomínio não consegue plantar um cookie de
// sessão com o mesmo nome.
const hostPrefix = "__Host-"

// NOTE: acompanha a validade do refresh token no provedor (30 dias no módulo
// cognito); um cookie que vence antes só pede um novo login.
const refreshCookieMaxAge = 30 * 24 * time.Hour

// NOTE: todos os cookies são HttpOnly: o JavaScript do painel nunca alcança um
// token.
type cookies struct {
	secure bool
}

func (c cookies) name(base string) string {
	if c.secure {
		return hostPrefix + base
	}
	return base
}

// WHY: SameSite=Lax, e não Strict, para a navegação vinda de um link de outro
// site chegar com a sessão, em vez de o painel mandar quem está logado entrar.
func (c cookies) set(w http.ResponseWriter, base, value string, maxAge time.Duration) {
	c.write(w, base, value, int(maxAge.Seconds()), http.SameSiteLaxMode)
}

func (c cookies) clear(w http.ResponseWriter, base string) {
	c.write(w, base, "", -1, http.SameSiteLaxMode)
}

func (c cookies) write(w http.ResponseWriter, base, value string, maxAgeSeconds int, sameSite http.SameSite) {
	http.SetCookie(w, &http.Cookie{
		Name:     c.name(base),
		Value:    value,
		Path:     "/",
		MaxAge:   maxAgeSeconds,
		HttpOnly: true,
		Secure:   c.secure,
		SameSite: sameSite,
	})
}

func (c cookies) value(r *http.Request, base string) string {
	cookie, err := r.Cookie(c.name(base))
	if err != nil {
		return ""
	}
	return cookie.Value
}

func (c cookies) setSession(w http.ResponseWriter, tokens core.Tokens) {
	c.set(w, accessCookie, tokens.AccessToken, tokens.ExpiresIn)
	c.set(w, idCookie, tokens.IDToken, tokens.ExpiresIn)
	if tokens.RefreshToken != "" {
		c.set(w, refreshCookie, tokens.RefreshToken, refreshCookieMaxAge)
	}
}

func (c cookies) clearSession(w http.ResponseWriter) {
	c.clear(w, accessCookie)
	c.clear(w, idCookie)
	c.clear(w, refreshCookie)
}

func (c cookies) sessionTokens(r *http.Request) core.SessionTokens {
	return core.SessionTokens{
		AccessToken:  c.value(r, accessCookie),
		IDToken:      c.value(r, idCookie),
		RefreshToken: c.value(r, refreshCookie),
	}
}
