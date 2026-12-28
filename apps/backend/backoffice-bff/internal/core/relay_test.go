package core

import (
	"context"
	"errors"
	"reflect"
	"testing"
)

type recordedCalls struct {
	tokens   []string
	failWith map[string]error
}

func (r *recordedCalls) call(accessToken string) error {
	r.tokens = append(r.tokens, accessToken)
	return r.failWith[accessToken]
}

func TestWithAccessTokenChamaComOTokenDaSessao(t *testing.T) {
	calls := &recordedCalls{}
	provider := &fakeProvider{}

	renewed, err := NewSessions(provider, provider, &fakeAuthorizations{}).WithAccessToken(
		context.Background(), SessionTokens{AccessToken: "valido", RefreshToken: "refresh"}, calls.call)

	if err != nil || renewed != nil {
		t.Fatalf("esperava a chamada sem renovação, recebido %+v e erro %v", renewed, err)
	}
	if !reflect.DeepEqual(calls.tokens, []string{"valido"}) {
		t.Fatalf("chamadas inesperadas: %v", calls.tokens)
	}
	if provider.refreshedWith != "" {
		t.Fatal("token válido não deveria gastar o refresh token")
	}
}

func TestWithAccessTokenRenovaUmaVezQuandoOTokenNaoValeMais(t *testing.T) {
	calls := &recordedCalls{failWith: map[string]error{"vencido": ErrUnauthenticated}}
	provider := &fakeProvider{refreshTokens: Tokens{AccessToken: "novo", IDToken: "id-novo"}}

	renewed, err := NewSessions(provider, provider, &fakeAuthorizations{}).WithAccessToken(
		context.Background(), SessionTokens{AccessToken: "vencido", RefreshToken: "refresh"}, calls.call)

	if err != nil {
		t.Fatalf("erro inesperado: %v", err)
	}
	want := Tokens{AccessToken: "novo", IDToken: "id-novo", RefreshToken: "refresh"}
	if renewed == nil || *renewed != want {
		t.Fatalf("renovação esperada %+v, recebida %+v", want, renewed)
	}
	if !reflect.DeepEqual(calls.tokens, []string{"vencido", "novo"}) {
		t.Fatalf("esperava repetir a chamada com o token novo, chamou com %v", calls.tokens)
	}
}

func TestWithAccessTokenSemAccessTokenRenovaAntesDeChamar(t *testing.T) {
	calls := &recordedCalls{}
	provider := &fakeProvider{refreshTokens: Tokens{AccessToken: "novo"}}

	renewed, err := NewSessions(provider, provider, &fakeAuthorizations{}).WithAccessToken(
		context.Background(), SessionTokens{RefreshToken: "refresh"}, calls.call)

	if err != nil || renewed == nil {
		t.Fatalf("esperava renovação, recebido %+v e erro %v", renewed, err)
	}
	if !reflect.DeepEqual(calls.tokens, []string{"novo"}) {
		t.Fatalf("chamadas inesperadas: %v", calls.tokens)
	}
}

func TestWithAccessTokenRepassaAFalhaDaChamadaSemRenovar(t *testing.T) {
	calls := &recordedCalls{failWith: map[string]error{"valido": errAccessDown}}
	provider := &fakeProvider{}

	_, err := NewSessions(provider, provider, &fakeAuthorizations{}).WithAccessToken(
		context.Background(), SessionTokens{AccessToken: "valido", RefreshToken: "refresh"}, calls.call)

	if !errors.Is(err, errAccessDown) {
		t.Fatalf("esperava a falha da API, recebido %v", err)
	}
	if provider.refreshedWith != "" {
		t.Fatal("falha da API não é sessão expirada: não deveria gastar o refresh token")
	}
}

func TestWithAccessTokenFalha(t *testing.T) {
	cases := map[string]struct {
		tokens   SessionTokens
		provider *fakeProvider
		calls    *recordedCalls
		want     error
	}{
		"sem tokens": {SessionTokens{}, &fakeProvider{}, &recordedCalls{}, ErrUnauthenticated},
		"token recusado e sem refresh": {
			SessionTokens{AccessToken: "vencido"},
			&fakeProvider{},
			&recordedCalls{failWith: map[string]error{"vencido": ErrUnauthenticated}},
			ErrUnauthenticated,
		},
		"refresh recusado": {
			SessionTokens{AccessToken: "vencido", RefreshToken: "refresh"},
			&fakeProvider{refreshError: ErrUnauthenticated},
			&recordedCalls{failWith: map[string]error{"vencido": ErrUnauthenticated}},
			ErrUnauthenticated,
		},
		"provedor fora do ar ao renovar": {
			SessionTokens{RefreshToken: "refresh"},
			&fakeProvider{refreshError: errProviderDown},
			&recordedCalls{},
			errProviderDown,
		},
		"token novo também recusado": {
			SessionTokens{RefreshToken: "refresh"},
			&fakeProvider{refreshTokens: Tokens{AccessToken: "novo"}},
			&recordedCalls{failWith: map[string]error{"novo": ErrUnauthenticated}},
			ErrUnauthenticated,
		},
	}
	for name, test := range cases {
		t.Run(name, func(t *testing.T) {
			_, err := NewSessions(test.provider, test.provider, &fakeAuthorizations{}).WithAccessToken(
				context.Background(), test.tokens, test.calls.call)

			if !errors.Is(err, test.want) {
				t.Fatalf("esperava %v, recebido %v", test.want, err)
			}
		})
	}
}
