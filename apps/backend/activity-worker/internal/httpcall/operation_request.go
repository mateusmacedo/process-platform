package httpcall

import (
	"encoding/json"
	"net/http"
	"net/url"
	"regexp"
	"slices"
	"strconv"
	"strings"

	"apps/backend/activity-worker/internal/core"
)

const (
	placePath   = "path"
	placeQuery  = "query"
	placeHeader = "header"
	placeBody   = "body"
)

const (
	contentTypeJSON = "application/json"
	contentTypeForm = "application/x-www-form-urlencoded"
)

const (
	invalidOperationMessage = "O contrato da operação não pode ser chamado com esta conexão. Revise a operação e a conexão."
	invalidValueMessage     = "O valor de um campo não cabe no lugar dele na chamada."
)

var operationMethods = map[string]bool{
	http.MethodGet: true, http.MethodHead: true, http.MethodPost: true,
	http.MethodPut: true, http.MethodPatch: true, http.MethodDelete: true,
}

// reservedHeaders são os cabeçalhos da conexão e da plataforma, que o contrato
// importado não escreve.
var reservedHeaders = map[string]bool{
	"authorization": true, "cookie": true, "host": true, "content-type": true,
	"content-length": true, "transfer-encoding": true, "connection": true,
	"traceparent": true, "tracestate": true, "baggage": true,
}

const proxyHeaderPrefix = "proxy-"

var pathParameter = regexp.MustCompile(`\{([^{}]+)\}`)

// placedValue é um valor da entrada com o lugar dele na chamada.
type placedValue struct {
	place core.HTTPInput
	value any
}

// operationCall monta a chamada pelo vínculo do contrato. O que a pessoa
// digita vira valor, e nunca rota, cabeçalho novo ou destino.
func operationCall(request core.Request) (call, error) {
	if request.Operation == nil || request.Operation.HTTP == nil {
		return call{}, invalidOperation()
	}
	binding := request.Operation.HTTP
	if !callable(request.Operation, request.Connection) {
		return call{}, invalidOperation()
	}
	values := placedValues(binding.Input, request.Input)
	path, err := operationPath(binding.Path, values)
	if err != nil {
		return call{}, err
	}
	headers, err := operationHeaders(request.Operation, values)
	if err != nil {
		return call{}, err
	}
	body, err := operationBody(binding, values)
	if err != nil {
		return call{}, err
	}
	target, err := joinTarget(request.Connection.Destination, path+operationQuery(values))
	if err != nil {
		return call{}, err
	}
	return call{method: binding.Method, target: target, body: body, contentType: bodyType(binding), headers: headers}, nil
}

func invalidOperation() error {
	return refused(core.CodeInvalidOperation, invalidOperationMessage, nil)
}

func invalidValue(field string) error {
	failure := refused(codeInvalidInput, invalidValueMessage, nil)
	failure.Fields = []core.FieldViolation{{Name: field, Message: core.FieldInvalid}}
	return failure
}

// callable confere o vínculo de novo, mesmo depois da publicação: a conexão
// pode ter mudado, e o destino é o ponto sensível (SSRF).
func callable(operation *core.Operation, connection core.Connection) bool {
	binding := operation.HTTP
	if !operationMethods[binding.Method] || !literalPath(binding.Path) {
		return false
	}
	for _, name := range []string{connection.AuthHeader, connection.IdempotencyHeader} {
		if name != "" && !headerName.MatchString(name) {
			return false
		}
	}
	for _, place := range binding.Input {
		if !validPlace(place, binding, connection) {
			return false
		}
	}
	return everyFieldPlaced(operation) && everyFieldFits(operation)
}

// literalPath confere o texto fixo do caminho: ele começa na raiz do serviço,
// não sai dela e não traz consulta nem fragmento.
func literalPath(path string) bool {
	if !strings.HasPrefix(path, "/") || strings.HasPrefix(path, "//") || strings.ContainsAny(path, "?#\\") {
		return false
	}
	decoded, err := url.PathUnescape(path)
	return err == nil && !hasDotSegment(decoded)
}

func hasDotSegment(path string) bool {
	segments := strings.FieldsFunc(path, func(char rune) bool { return char == '/' || char == '\\' })
	return slices.Contains(segments, ".") || slices.Contains(segments, "..")
}

func validPlace(place core.HTTPInput, binding *core.HTTPBinding, connection core.Connection) bool {
	switch place.In {
	case placePath:
		return strings.Contains(binding.Path, "{"+place.Name+"}")
	case placeQuery:
		return place.Name != ""
	case placeHeader:
		return freeHeader(place.Name, connection)
	case placeBody:
		return binding.ContentType == contentTypeJSON || (binding.ContentType == contentTypeForm && place.Name != "")
	default:
		return false
	}
}

// freeHeader diz se o contrato pode escrever o cabeçalho: ele não é da
// plataforma nem o da autenticação ou da idempotência da conexão.
func freeHeader(name string, connection core.Connection) bool {
	lower := strings.ToLower(name)
	if !headerName.MatchString(name) || reservedHeaders[lower] || strings.HasPrefix(lower, proxyHeaderPrefix) {
		return false
	}
	return !strings.EqualFold(name, connection.AuthHeader) && !strings.EqualFold(name, connection.IdempotencyHeader)
}

// everyFieldPlaced confere que cada campo tem lugar escrito e que cada
// parâmetro do caminho tem um campo.
//
// WHY: o campo sem lugar sumiria da chamada sem ninguém saber.
func everyFieldPlaced(operation *core.Operation) bool {
	binding := operation.HTTP
	for _, field := range operation.Input {
		if !slices.ContainsFunc(binding.Input, func(place core.HTTPInput) bool { return place.Field == field.Name }) {
			return false
		}
	}
	for _, field := range operation.Output {
		if !slices.ContainsFunc(binding.Output, func(place core.HTTPOutput) bool { return place.Field == field.Name }) {
			return false
		}
	}
	for _, parameter := range pathParameter.FindAllStringSubmatch(binding.Path, -1) {
		if !slices.ContainsFunc(binding.Input, func(place core.HTTPInput) bool {
			return place.In == placePath && place.Name == parameter[1]
		}) {
			return false
		}
	}
	return true
}

// everyFieldFits confere que o objeto e a lista só vão aonde cabem. O corpo em
// JSON leva qualquer campo; a consulta e o formulário levam também a lista de
// valores simples, com o nome repetido em cada item, a forma padrão do OpenAPI;
// o caminho e o cabeçalho, só o valor simples.
func everyFieldFits(operation *core.Operation) bool {
	for _, place := range operation.HTTP.Input {
		index := slices.IndexFunc(operation.Input, func(field core.OperationField) bool { return field.Name == place.Field })
		if index < 0 || operation.Input[index].IsSimple() {
			continue
		}
		repeats := place.In == placeQuery || place.In == placeBody
		inJSON := place.In == placeBody && operation.HTTP.ContentType == contentTypeJSON
		if !inJSON && !(repeats && operation.Input[index].IsSimpleList()) {
			return false
		}
	}
	return true
}

// placedValues junta cada lugar do contrato ao valor da entrada; o campo
// opcional sem valor fica de fora.
func placedValues(places []core.HTTPInput, input map[string]any) []placedValue {
	values := make([]placedValue, 0, len(places))
	for _, place := range places {
		if value := input[place.Field]; value != nil {
			values = append(values, placedValue{place: place, value: value})
		}
	}
	return values
}

// operationPath troca cada parâmetro do caminho pelo valor, escapado como um
// segmento só.
func operationPath(path string, values []placedValue) (string, error) {
	segments := make(map[string]string)
	for _, placed := range values {
		if placed.place.In != placePath {
			continue
		}
		text := plainText(placed.value)
		if text == "" || hasDotSegment(text) {
			return "", invalidValue(placed.place.Field)
		}
		segments[placed.place.Name] = url.PathEscape(text)
	}
	var built strings.Builder
	last := 0
	for _, match := range pathParameter.FindAllStringSubmatchIndex(path, -1) {
		segment, found := segments[path[match[2]:match[3]]]
		if !found {
			return "", invalidOperation()
		}
		built.WriteString(escapedLiteral(path[last:match[0]]))
		built.WriteString(segment)
		last = match[1]
	}
	built.WriteString(escapedLiteral(path[last:]))
	return built.String(), nil
}

// escapedLiteral escapa o texto fixo do caminho, que o contrato pode trazer
// escapado ou não.
//
// WHY: com um caractere sem escape no caminho, o url.URL refaz o escape do
// caminho inteiro e devolve à barra do valor o papel de separador.
func escapedLiteral(literal string) string {
	decoded, err := url.PathUnescape(literal)
	if err != nil {
		decoded = literal
	}
	return (&url.URL{Path: decoded}).EscapedPath()
}

// operationQuery monta a consulta na ordem do contrato.
func operationQuery(values []placedValue) string {
	var pairs []string
	for _, placed := range values {
		if placed.place.In != placeQuery {
			continue
		}
		for _, text := range plainTexts(placed.value) {
			pairs = append(pairs, queryText(placed.place.Name)+"="+queryText(text))
		}
	}
	if len(pairs) == 0 {
		return ""
	}
	return "?" + strings.Join(pairs, "&")
}

// queryText escapa um texto da consulta com o espaço como %20.
//
// WHY: o "+" no lugar do espaço só vale em formulário; na consulta, há serviço
// que o lê como sinal de mais.
func queryText(text string) string {
	return strings.ReplaceAll(url.QueryEscape(text), "+", "%20")
}

func operationHeaders(operation *core.Operation, values []placedValue) (http.Header, error) {
	headers := make(http.Header)
	if len(operation.Output) > 0 {
		headers.Set("Accept", contentTypeJSON)
	}
	for _, placed := range values {
		if placed.place.In != placeHeader {
			continue
		}
		text := plainText(placed.value)
		if hasControl(text) {
			return nil, invalidValue(placed.place.Field)
		}
		headers.Set(placed.place.Name, text)
	}
	return headers, nil
}

// hasControl acha o caractere de controle, que abriria uma linha nova no
// cabeçalho.
func hasControl(text string) bool {
	return strings.ContainsFunc(text, func(char rune) bool { return char < ' ' || char == 0x7f })
}

// bodyType é o tipo do corpo enviado; vazio na operação que não leva campo no
// corpo.
func bodyType(binding *core.HTTPBinding) string {
	if !slices.ContainsFunc(binding.Input, func(place core.HTTPInput) bool { return place.In == placeBody }) {
		return ""
	}
	return binding.ContentType
}

func operationBody(binding *core.HTTPBinding, values []placedValue) (string, error) {
	switch bodyType(binding) {
	case contentTypeJSON:
		return jsonBody(values)
	case contentTypeForm:
		return formBody(values), nil
	default:
		return "", nil
	}
}

func jsonBody(values []placedValue) (string, error) {
	members := make(map[string]any)
	var body any = members
	for _, placed := range values {
		if placed.place.In != placeBody {
			continue
		}
		if placed.place.Name == "" {
			body = placed.value
			continue
		}
		members[placed.place.Name] = placed.value
	}
	encoded, err := json.Marshal(body)
	if err != nil {
		return "", refused(codeInvalidInput, "Não foi possível montar o corpo da operação.", nil)
	}
	return string(encoded), nil
}

func formBody(values []placedValue) string {
	form := make(url.Values)
	for _, placed := range values {
		if placed.place.In == placeBody {
			form[placed.place.Name] = plainTexts(placed.value)
		}
	}
	return form.Encode()
}

// plainTexts escreve o valor simples uma vez e a lista, uma vez por item.
func plainTexts(value any) []string {
	items, isList := value.([]any)
	if !isList {
		return []string{plainText(value)}
	}
	texts := make([]string, 0, len(items))
	for _, item := range items {
		texts = append(texts, plainText(item))
	}
	return texts
}

// plainText escreve o valor fora do JSON: o número sai sem expoente e sem
// casa decimal à toa.
func plainText(value any) string {
	switch typed := value.(type) {
	case string:
		return typed
	case float64:
		return strconv.FormatFloat(typed, 'f', -1, 64)
	case bool:
		return strconv.FormatBool(typed)
	default:
		return ""
	}
}
