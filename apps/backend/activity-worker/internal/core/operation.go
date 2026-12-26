package core

import (
	"errors"
	"fmt"
	"slices"
	"sort"
	"time"
)

// FieldType é o tipo de um campo da operação, no recorte do ADR 0035.
type FieldType string

const (
	FieldText    FieldType = "text"
	FieldNumber  FieldType = "number"
	FieldBoolean FieldType = "boolean"
	FieldDate    FieldType = "date"
	FieldChoice  FieldType = "choice"
)

var knownFieldTypes = map[FieldType]bool{
	FieldText: true, FieldNumber: true, FieldBoolean: true, FieldDate: true, FieldChoice: true,
}

// Mensagens da violação de um campo, iguais na entrada conferida pelo esquema
// do catálogo e na conferida pela operação.
const (
	FieldRequired   = "Campo obrigatório."
	FieldUnexpected = "Campo não previsto na atividade."
	FieldNotOption  = "Valor fora das opções permitidas."
	FieldWrongType  = "Tipo de valor inválido."
	FieldBadFormat  = "Formato inválido."
	FieldInvalid    = "Valor inválido."
)

// Operation é a operação do contrato de serviço que a etapa chama, já
// resolvida pelo interpretador: os campos que ela recebe e devolve e onde cada
// um fica no transporte. Ref é o id dela no documento do processo.
type Operation struct {
	Ref    string           `json:"ref"`
	Input  []OperationField `json:"input"`
	Output []OperationField `json:"output"`
	HTTP   *HTTPBinding     `json:"http,omitempty"`
}

// OperationField é um campo da entrada ou da saída; Options só tem valores no
// tipo choice.
type OperationField struct {
	Name     string    `json:"name"`
	Type     FieldType `json:"type"`
	Required bool      `json:"required"`
	Options  []string  `json:"options,omitempty"`
}

// HTTPBinding diz como a operação viaja por HTTP. ContentType é vazio na
// operação sem corpo.
type HTTPBinding struct {
	Method      string       `json:"method"`
	Path        string       `json:"path"`
	ContentType string       `json:"contentType,omitempty"`
	Input       []HTTPInput  `json:"input"`
	Output      []HTTPOutput `json:"output"`
	Faults      []HTTPFault  `json:"faults"`
}

// HTTPInput é o lugar de um campo da entrada no pedido; Name vazio, no corpo,
// diz que o valor do campo é o corpo inteiro.
type HTTPInput struct {
	Field string `json:"field"`
	In    string `json:"in"`
	Name  string `json:"name"`
}

// HTTPOutput é o lugar de um campo da saída na resposta; Name vazio diz que o
// valor do campo é a resposta inteira.
type HTTPOutput struct {
	Field string `json:"field"`
	Name  string `json:"name"`
}

// HTTPFault liga um estado da resposta ao código do erro que o processo lança.
type HTTPFault struct {
	Status int    `json:"status"`
	Code   string `json:"code"`
}

// Validate confere a entrada contra os campos da operação.
func (o *Operation) Validate(input map[string]any) []FieldViolation {
	return CheckFields(o.Input, input)
}

// readsOnly diz se a operação só consulta o serviço, e por isso se repete sem
// risco.
func (o *Operation) readsOnly() bool {
	return o.HTTP != nil && (o.HTTP.Method == "GET" || o.HTTP.Method == "HEAD")
}

// check confere o que o núcleo usa da operação; o vínculo com o transporte é
// conferido pelo conector dele.
func (o *Operation) check() error {
	if o == nil {
		return errors.New("operação ausente")
	}
	for _, field := range slices.Concat(o.Input, o.Output) {
		if !knownFieldTypes[field.Type] {
			return fmt.Errorf("campo de tipo desconhecido na operação %s", o.Ref)
		}
	}
	return nil
}

// CheckFields confere os valores contra os campos declarados e devolve os
// recusados, em ordem de nome, sem os valores. Valor nulo conta como ausente.
func CheckFields(fields []OperationField, values map[string]any) []FieldViolation {
	var found []FieldViolation
	declared := make(map[string]bool, len(fields))
	for _, field := range fields {
		declared[field.Name] = true
		if message := field.violation(values[field.Name]); message != "" {
			found = append(found, FieldViolation{Name: field.Name, Message: message})
		}
	}
	for name := range values {
		if !declared[name] {
			found = append(found, FieldViolation{Name: name, Message: FieldUnexpected})
		}
	}
	sort.Slice(found, func(i, j int) bool { return found[i].Name < found[j].Name })
	return found
}

func (f OperationField) violation(value any) string {
	if value == nil {
		if f.Required {
			return FieldRequired
		}
		return ""
	}
	switch f.Type {
	case FieldNumber:
		if _, isNumber := value.(float64); !isNumber {
			return FieldWrongType
		}
		return ""
	case FieldBoolean:
		if _, isBoolean := value.(bool); !isBoolean {
			return FieldWrongType
		}
		return ""
	default:
		return f.textViolation(value)
	}
}

func (f OperationField) textViolation(value any) string {
	text, isText := value.(string)
	if !isText {
		return FieldWrongType
	}
	if f.Type == FieldChoice && !slices.Contains(f.Options, text) {
		return FieldNotOption
	}
	if f.Type == FieldDate {
		if _, err := time.Parse(time.DateOnly, text); err != nil {
			return FieldBadFormat
		}
	}
	return ""
}
