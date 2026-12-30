package main

import (
	"sync"
	"time"
)

const (
	clientEventLinesPerWindow    = 40
	clientEventMeasuresPerWindow = 120
	clientEventWindow            = 10 * time.Minute
)

// clientEventCeiling limita quanto o relato de uma pessoa escreve por janela de
// tempo: linhas de log para os erros, observações de medida para os avisos.
//
// WHY: o painel já limita o que cada aba envia; este teto protege o log e a
// medida de um painel com defeito e de um cliente forjado. É em memória, por processo: o BFF não
// guarda estado, e na Lambda cada instância conta a sua janela.
type clientEventCeiling struct {
	mu       sync.Mutex
	openedAt time.Time
	limit    int
	written  map[string]int
}

func newClientEventCeiling(limit int) *clientEventCeiling {
	return &clientEventCeiling{limit: limit, written: map[string]int{}}
}

// take reserva até `asked` eventos para a pessoa e devolve quantas cabem.
//
// WHY: a janela é uma só para todos; ao virar, a contagem recomeça vazia, e o mapa
// não cresce com quem já saiu.
func (c *clientEventCeiling) take(person string, asked int) int {
	c.mu.Lock()
	defer c.mu.Unlock()
	now := time.Now()
	if now.Sub(c.openedAt) >= clientEventWindow {
		c.openedAt = now
		clear(c.written)
	}
	granted := min(asked, c.limit-c.written[person])
	c.written[person] += granted
	return granted
}
