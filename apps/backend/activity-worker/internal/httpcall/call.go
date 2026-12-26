package httpcall

import (
	"net/http"
	"net/url"
	"regexp"
	"strings"

	"apps/backend/activity-worker/internal/core"
)

// call é a requisição tirada da entrada da atividade; headers são os do
// contrato importado, que a http.request não tem.
type call struct {
	method      string
	target      string
	body        string
	contentType string
	headers     http.Header
}

var allowedMethods = map[string]bool{"GET": true, "POST": true, "PUT": true, "PATCH": true, "DELETE": true}

// headerName casa o token de nome de cabeçalho da RFC 9110.
var headerName = regexp.MustCompile("^[!#$%&'*+.^_`|~0-9A-Za-z-]+$")

// parseCall confere a entrada e a conexão de novo, mesmo depois do esquema:
// o conector não confia que cada chamador validou, e o destino é o ponto
// sensível (SSRF).
func parseCall(request core.Request) (call, error) {
	method, _ := request.Input["method"].(string)
	path, _ := request.Input["path"].(string)
	body, _ := request.Input["body"].(string)
	contentType, _ := request.Input["contentType"].(string)
	if !allowedMethods[method] {
		return call{}, refused(codeInvalidInput, "O método da requisição HTTP não é aceito.", nil)
	}
	for _, name := range []string{request.Connection.AuthHeader, request.Connection.IdempotencyHeader} {
		if name != "" && !headerName.MatchString(name) {
			return call{}, refused(codeInvalidConnection, "A conexão tem um nome de cabeçalho inválido.", nil)
		}
	}
	target, err := joinTarget(request.Connection.Destination, path)
	if err != nil {
		return call{}, err
	}
	return call{method: method, target: target, body: body, contentType: contentType}, nil
}

// joinTarget junta o caminho da entrada ao destino da conexão. O caminho não
// troca o host nem sai do caminho base do destino.
//
// WHY: o erro do url.Parse cita o texto inteiro, que pode levar token na
// query; ele não vira causa, para não chegar ao log.
func joinTarget(destination, path string) (string, error) {
	base, err := url.Parse(destination)
	if err != nil || (base.Scheme != "http" && base.Scheme != "https") || base.Host == "" || base.User != nil {
		return "", refused(codeInvalidDestination, invalidDestinationMessage, nil)
	}
	relative, err := url.Parse(path)
	if err != nil || !relativePath(relative) {
		return "", refused(codeInvalidInput, "O caminho da requisição HTTP deve começar com / e ficar dentro do destino da conexão.", nil)
	}
	target := base.JoinPath(relative.EscapedPath())
	target.RawQuery = joinQuery(base.RawQuery, relative.RawQuery)
	return target.String(), nil
}

func relativePath(relative *url.URL) bool {
	if relative.Scheme != "" || relative.Host != "" || relative.User != nil || relative.Fragment != "" {
		return false
	}
	if !strings.HasPrefix(relative.Path, "/") || strings.HasPrefix(relative.Path, "//") {
		return false
	}
	for _, segment := range strings.Split(relative.Path, "/") {
		if segment == ".." {
			return false
		}
	}
	return true
}

func joinQuery(base, extra string) string {
	switch {
	case base == "":
		return extra
	case extra == "":
		return base
	default:
		return base + "&" + extra
	}
}
