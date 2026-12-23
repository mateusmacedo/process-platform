# 14. Campos repetíveis

Estado: não iniciada | Issue: [#114](https://github.com/mateusmacedo/process-platform/issues/114) (milestone `14 Campos repetíveis`) | Depende de: [13](./13-campos-condicionais.md)

## Objetivo

Um grupo de subcampos que se repete em linhas, como a lista de sócios com nome e documento.

## O que já está decidido

Decisões do mantenedor de 22/12/2026, no [relatório da entrega 12](./12-relatorio-de-decisoes.md): grupo com subcampos, um nível só, com teto de linhas. Grupo dentro de grupo fica fora.

## O que já foi levantado (22/12/2026, conferir de novo no 14.1)

- O ADR 0041 deixou de fora a "lista de objetos com campos", porque "traz objeto aninhado, que o contrato recusa, e um formulário de tabela no painel". A revisão dele vem antes do código.
- O ADR 0035 põe o objeto aninhado como gatilho de revisão do recorte de JSON Schema.
- A lista simples aceita até 100 itens (`StepField.MAX_ITEMS`). A projeção da execução grava `steps` e `activations` no mesmo item do DynamoDB, com limite de 400 KB, e reenvia todo o `data` a cada passo: o teto de linhas e de subcampos sai dessa conta.
- O ADR 0041 avisa que o tipo de campo está repetido em `process-graph`, `run`, `task`, dois esquemas de evento, no OpenAPI do `task` e no painel, e que um tipo novo muda todos de uma vez. O OpenAPI do `run` também o repete.
- As expressões já aceitam `size()`, `in`, `all`, `exists`, `exists_one`, `map` e `filter` sobre listas.

## Passos

- [ ] 14.1 Refazer o levantamento contra a `main`, calcular os tetos e escrever aqui os passos definitivos.
- [ ] 14.2 Revisão do ADR 0041 (e do gatilho do ADR 0035): formato do valor, tetos, leitura pelas expressões e uso no "para cada".
- [ ] 14.3 Contratos e núcleo: tipo novo no grafo, validação do rascunho, conformidade e versões antigas.
- [ ] 14.4 `task` e `run`: conferência por linha e por subcampo, projeção e histórico.
- [ ] 14.5 Painel: grupo no construtor, linhas na tarefa e na simulação, histórico.
- [ ] 14.6 E2E, documentação, conferência no navegador e esteira completa.

## Perguntas em aberto para o 14.1

- Quais tipos um subcampo aceita, e a condição da entrega 13 vale dentro da linha?
- O "para cada" pode iterar sobre um grupo?

## Registro

- 22/12/2026: plano aberto na sessão da entrega 12, com as decisões e o levantamento acima.
