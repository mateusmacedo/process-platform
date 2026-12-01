package core

import (
	"context"
	"errors"
	"fmt"
)

// NOTE: devolve ErrUnauthenticated quando a API recusa o token sem processar a
// chamada.
type AuthorizedCall func(accessToken string) error

// WHY: o access token vence antes da sessão; ela é renovada uma única vez e a
// chamada se repete, o que é seguro porque a API recusou a primeira sem
// processá-la. Os tokens renovados voltam para o entrypoint regravar os
// cookies.
func (s *Sessions) WithAccessToken(ctx context.Context, tokens SessionTokens, call AuthorizedCall) (*Tokens, error) {
	if tokens.AccessToken != "" {
		err := call(tokens.AccessToken)
		if !errors.Is(err, ErrUnauthenticated) {
			return nil, err
		}
	}
	if tokens.RefreshToken == "" {
		return nil, ErrUnauthenticated
	}

	renewed, err := s.provider.Refresh(ctx, tokens.RefreshToken)
	if err != nil {
		return nil, fmt.Errorf("renovar o access token: %w", err)
	}
	renewed = keepingRefreshToken(renewed, tokens.RefreshToken)
	return &renewed, call(renewed.AccessToken)
}
