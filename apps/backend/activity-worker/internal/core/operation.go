package core

import (
	"errors"
	"fmt"
	"slices"
	"sort"
	"strconv"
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
	FieldObject  FieldType = "object"
	FieldList    FieldType = "list"
)

var simpleFieldTypes = map[FieldType]bool{
	FieldText: true, FieldNumber: true, FieldBoolean: true, FieldDate: true, FieldChoice: true,
}

// maxFieldDepth limita quantos campos cabem um dentro do outro: os 5 níveis que
// o desenho aceita, com a lista e o item dela contados em cada um.
const maxFieldDepth = 10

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
// um fica no transporte, que é um dos dois. Ref é o id dela no documento do
// processo.
type Operation struct {
	Ref    string           `json:"ref"`
	Input  []OperationField `json:"input"`
	Output []OperationField `json:"output"`
	HTTP   *HTTPBinding     `json:"http,omitempty"`
	SOAP   *SOAPBinding     `json:"soap,omitempty"`
}

// OperationField é um campo da entrada ou da saída. Options só tem valores no
// tipo choice; Fields, no tipo object; e Item, no tipo list, é o campo sem nome
// que descreve cada item.
type OperationField struct {
	Name     string           `json:"name"`
	Type     FieldType        `json:"type"`
	Required bool             `json:"required"`
	Options  []string         `json:"options,omitempty"`
	Fields   []OperationField `json:"fields,omitempty"`
	Item     *OperationField  `json:"item,omitempty"`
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
		if !field.known(maxFieldDepth) {
			return fmt.Errorf("campo de tipo desconhecido na operação %s", o.Ref)
		}
	}
	return nil
}

// known diz se o campo e o que há dentro dele têm um tipo que o worker lê, sem
// lista de listas.
func (f OperationField) known(depth int) bool {
	if depth == 0 {
		return false
	}
	switch f.Type {
	case FieldObject:
		return !slices.ContainsFunc(f.Fields, func(member OperationField) bool { return !member.known(depth - 1) })
	case FieldList:
		return f.Item != nil && f.Item.Type != FieldList && f.Item.known(depth-1)
	default:
		return simpleFieldTypes[f.Type]
	}
}

// IsSimple diz se o campo leva um valor só, e não um objeto nem uma lista.
func (f OperationField) IsSimple() bool {
	return simpleFieldTypes[f.Type]
}

// IsSimpleList diz se o campo é uma lista de valores simples.
func (f OperationField) IsSimpleList() bool {
	return f.Type == FieldList && f.Item != nil && f.Item.IsSimple()
}

// CheckFields confere os valores contra os campos declarados, também dentro dos
// objetos e das listas, e devolve os recusados, em ordem de caminho
// ("itens[0].codigo"), sem os valores. Valor nulo conta como ausente.
func CheckFields(fields []OperationField, values map[string]any) []FieldViolation {
	found := memberViolations("", fields, values)
	sort.Slice(found, func(i, j int) bool { return found[i].Name < found[j].Name })
	return found
}

func memberViolations(prefix string, fields []OperationField, values map[string]any) []FieldViolation {
	var found []FieldViolation
	declared := make(map[string]bool, len(fields))
	for _, field := range fields {
		declared[field.Name] = true
		found = append(found, field.violations(prefix+field.Name, values[field.Name])...)
	}
	for name := range values {
		if !declared[name] {
			found = append(found, FieldViolation{Name: prefix + name, Message: FieldUnexpected})
		}
	}
	return found
}

func (f OperationField) violations(path string, value any) []FieldViolation {
	if value == nil {
		if f.Required {
			return []FieldViolation{{Name: path, Message: FieldRequired}}
		}
		return nil
	}
	switch f.Type {
	case FieldObject:
		members, isObject := value.(map[string]any)
		if !isObject {
			return []FieldViolation{{Name: path, Message: FieldWrongType}}
		}
		return memberViolations(path+".", f.Fields, members)
	case FieldList:
		return f.itemViolations(path, value)
	default:
		if message := f.simpleViolation(value); message != "" {
			return []FieldViolation{{Name: path, Message: message}}
		}
		return nil
	}
}

// itemViolations para no primeiro item recusado.
//
// WHY: uma lista longa com o mesmo erro em cada item encheria o retorno.
func (f OperationField) itemViolations(path string, value any) []FieldViolation {
	items, isList := value.([]any)
	if !isList {
		return []FieldViolation{{Name: path, Message: FieldWrongType}}
	}
	for index, item := range items {
		at := path + "[" + strconv.Itoa(index) + "]"
		if item == nil {
			return []FieldViolation{{Name: at, Message: FieldWrongType}}
		}
		if found := f.Item.violations(at, item); len(found) > 0 {
			return found
		}
	}
	return nil
}

// DeclaredOnly devolve os valores só com o que os campos declaram, em qualquer
// nível, e sem os nulos.
//
// WHY: o serviço pode responder mais do que o contrato diz, e isso não é erro.
func DeclaredOnly(fields []OperationField, values map[string]any) map[string]any {
	kept := make(map[string]any, len(fields))
	for _, field := range fields {
		if value := values[field.Name]; value != nil {
			kept[field.Name] = field.declared(value)
		}
	}
	return kept
}

func (f OperationField) declared(value any) any {
	switch typed := value.(type) {
	case map[string]any:
		if f.Type == FieldObject {
			return DeclaredOnly(f.Fields, typed)
		}
	case []any:
		if f.Type == FieldList {
			items := make([]any, 0, len(typed))
			for _, item := range typed {
				items = append(items, f.Item.declared(item))
			}
			return items
		}
	}
	return value
}

func (f OperationField) simpleViolation(value any) string {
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
