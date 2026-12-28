package main

import (
	"encoding/json"
	"errors"
	"io"
	"net/http"
)

var (
	errBodyTooLarge    = errors.New("corpo grande demais")
	errInvalidBody     = errors.New("corpo fora do esquema")
	errTrailingContent = errors.New("conteúdo depois do corpo")
)

// readClosedJSON lê o corpo JSON de um esquema fechado: um objeto só, sem campo
// desconhecido e dentro do limite.
//
// WHY: o erro do `json` pode citar um trecho do corpo; ele não é embrulhado,
// para não chegar ao log.
func readClosedJSON(w http.ResponseWriter, r *http.Request, maxBytes int64, target any) error {
	decoder := json.NewDecoder(http.MaxBytesReader(w, r.Body, maxBytes))
	decoder.DisallowUnknownFields()
	err := decoder.Decode(target)
	if err == nil {
		err = requireEndOfBody(decoder)
	}
	var tooLarge *http.MaxBytesError
	if errors.As(err, &tooLarge) {
		return errBodyTooLarge
	}
	if err != nil {
		return errInvalidBody
	}
	return nil
}

func requireEndOfBody(decoder *json.Decoder) error {
	_, err := decoder.Token()
	if errors.Is(err, io.EOF) {
		return nil
	}
	if err != nil {
		return err
	}
	return errTrailingContent
}
