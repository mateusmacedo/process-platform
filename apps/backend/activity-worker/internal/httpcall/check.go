package httpcall

import (
	"context"
	"errors"
	"net/http"

	"apps/backend/activity-worker/internal/core"
	"apps/backend/activity-worker/internal/outbound"
)

// Check chama a API externa da conferência com GET, pelo mesmo cliente
// protegido das atividades, e decide pelo status. O corpo não é lido.
//
// WHY: o erro do cliente pode citar o endereço, que leva o valor conferido;
// só o código do passo sai daqui.
func (c *Connector) Check(ctx context.Context, call core.CheckCall) core.CheckOutcome {
	request, code := c.newCheckRequest(ctx, call)
	if code != "" {
		return core.CheckOutcome{Verdict: core.VerdictUnavailable, Code: code}
	}
	response, err := c.client.Exchange(request)
	if err != nil {
		return core.CheckOutcome{Verdict: core.VerdictUnavailable, Code: checkTransportCode(err)}
	}
	defer response.Body.Close()
	return checkVerdict(response.StatusCode)
}

func (c *Connector) newCheckRequest(ctx context.Context, call core.CheckCall) (*http.Request, string) {
	connection := call.Connection
	if connection.AuthHeader != "" && !outbound.ValidHeaderName(connection.AuthHeader) {
		return nil, core.CheckInvalidConnection
	}
	target, err := outbound.Target(connection.Destination, call.Target)
	if err != nil {
		return nil, core.CheckInvalidConnection
	}
	request, err := http.NewRequestWithContext(ctx, http.MethodGet, target, nil)
	if err != nil {
		return nil, core.CheckInvalidConnection
	}
	request.Header.Set("User-Agent", outbound.UserAgent)
	if connection.AuthHeader != "" && connection.SecretConfigured {
		secret, err := c.client.Secret(ctx, call.WorkspaceID, connection.ID)
		if err != nil {
			return nil, core.CheckSecretUnavailable
		}
		request.Header.Set(connection.AuthHeader, secret)
	}
	return request, ""
}

func checkTransportCode(err error) string {
	var failure *core.CallError
	if errors.As(err, &failure) && failure.Code == outbound.CodeDestinationBlocked {
		return core.CheckDestinationBlocked
	}
	return core.CheckCallFailed
}

// checkVerdict traduz o status: 2xx aceita, as quatro recusas recusam e o
// resto é indisponível.
func checkVerdict(status int) core.CheckOutcome {
	switch {
	case status >= http.StatusOK && status < http.StatusMultipleChoices:
		return core.CheckOutcome{Verdict: core.VerdictAccepted}
	case status == http.StatusBadRequest, status == http.StatusNotFound,
		status == http.StatusGone, status == http.StatusUnprocessableEntity:
		return core.CheckOutcome{Verdict: core.VerdictRefused}
	default:
		return core.CheckOutcome{Verdict: core.VerdictUnavailable, Code: core.CheckUnexpectedStatus}
	}
}
