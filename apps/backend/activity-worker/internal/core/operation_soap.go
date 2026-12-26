package core

// SOAPBinding diz como a operação viaja por SOAP. Action é vazio na operação
// sem ação, e Output é nil na que não responde.
type SOAPBinding struct {
	Version string       `json:"version"`
	Action  string       `json:"action,omitempty"`
	Input   SOAPMessage  `json:"input"`
	Output  *SOAPMessage `json:"output,omitempty"`
	Faults  []SOAPFault  `json:"faults"`
}

// ElementName é o nome de um elemento; Namespace é vazio no que não tem espaço
// de nomes.
type ElementName struct {
	Name      string `json:"name"`
	Namespace string `json:"namespace,omitempty"`
}

// SOAPMessage é o elemento do corpo do envelope com os elementos dos campos, na
// ordem em que o serviço os espera.
type SOAPMessage struct {
	Element ElementName `json:"element"`
	Parts   []SOAPPart  `json:"parts"`
}

// SOAPPart liga um campo ao elemento dele. Cada nível tem a sua parte, e a de
// fora vem antes das de dentro: a de "cliente" diz o elemento que envolve o de
// "cliente.nome", e a de "itens", o que se repete em cada item, com o de
// "itens.codigo" dentro.
type SOAPPart struct {
	Path string `json:"path"`
	ElementName
}

// SOAPFault liga o elemento do detalhe de um Fault ao código do erro que o
// processo lança.
type SOAPFault struct {
	Element ElementName `json:"element"`
	Code    string      `json:"code"`
}
