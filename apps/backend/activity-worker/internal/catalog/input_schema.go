package catalog

import (
	"bytes"
	"errors"
	"fmt"
	"sort"
	"strings"

	"github.com/santhosh-tekuri/jsonschema/v6"
	"github.com/santhosh-tekuri/jsonschema/v6/kind"

	"apps/backend/activity-worker/internal/core"
)

// rootField nomeia a violação que não é de um campo, como a entrada que não é
// um objeto.
const rootField = "input"

// inputSchema implementa core.InputValidator com o esquema compilado.
type inputSchema struct {
	schema *jsonschema.Schema
}

// compileInput compila o esquema de entrada da versão.
//
// WHY: o recorte do ADR 0035 tem `format: date`, que o draft 2020-12 só anota;
// AssertFormat faz o formato valer como regra.
func compileInput(ref core.ActivityRef, raw []byte) (inputSchema, error) {
	document, err := jsonschema.UnmarshalJSON(bytes.NewReader(raw))
	if err != nil {
		return inputSchema{}, fmt.Errorf("input: %w", err)
	}
	location := "mem://catalog/" + ref.TaskName() + "/input.json"
	compiler := jsonschema.NewCompiler()
	compiler.AssertFormat()
	if err := compiler.AddResource(location, document); err != nil {
		return inputSchema{}, fmt.Errorf("input: %w", err)
	}
	schema, err := compiler.Compile(location)
	if err != nil {
		return inputSchema{}, fmt.Errorf("input: %w", err)
	}
	return inputSchema{schema: schema}, nil
}

// Validate devolve os campos recusados, em ordem de nome; vazio quando a
// entrada segue o esquema.
func (s inputSchema) Validate(input map[string]any) []core.FieldViolation {
	err := s.schema.Validate(input)
	if err == nil {
		return nil
	}
	var validationErr *jsonschema.ValidationError
	if !errors.As(err, &validationErr) {
		return []core.FieldViolation{{Name: rootField, Message: core.FieldInvalid}}
	}
	var found []core.FieldViolation
	collect(validationErr, &found)
	sort.Slice(found, func(i, j int) bool {
		if found[i].Name != found[j].Name {
			return found[i].Name < found[j].Name
		}
		return found[i].Message < found[j].Message
	})
	return found
}

func collect(validationErr *jsonschema.ValidationError, found *[]core.FieldViolation) {
	if len(validationErr.Causes) == 0 {
		*found = append(*found, describe(validationErr)...)
		return
	}
	for _, cause := range validationErr.Causes {
		collect(cause, found)
	}
}

func describe(validationErr *jsonschema.ValidationError) []core.FieldViolation {
	location := strings.Join(validationErr.InstanceLocation, ".")
	switch errorKind := validationErr.ErrorKind.(type) {
	case *kind.Required:
		return fieldsWith(location, errorKind.Missing, core.FieldRequired)
	case *kind.AdditionalProperties:
		return fieldsWith(location, errorKind.Properties, core.FieldUnexpected)
	case *kind.Enum:
		return []core.FieldViolation{{Name: fieldName(location, ""), Message: core.FieldNotOption}}
	case *kind.Type:
		return []core.FieldViolation{{Name: fieldName(location, ""), Message: core.FieldWrongType}}
	case *kind.Format:
		return []core.FieldViolation{{Name: fieldName(location, ""), Message: core.FieldBadFormat}}
	default:
		return []core.FieldViolation{{Name: fieldName(location, ""), Message: core.FieldInvalid}}
	}
}

func fieldsWith(location string, names []string, message string) []core.FieldViolation {
	fields := make([]core.FieldViolation, 0, len(names))
	for _, name := range names {
		fields = append(fields, core.FieldViolation{Name: fieldName(location, name), Message: message})
	}
	return fields
}

func fieldName(location, name string) string {
	switch {
	case location == "" && name == "":
		return rootField
	case location == "":
		return name
	case name == "":
		return location
	default:
		return location + "." + name
	}
}
