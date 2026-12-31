# Conferência pela tela: a chave da operação assistida e o dado inexistente

Feita em 31/12/2026, das 17:43 às 18:36, no Floci, com a `main` em `e78c1c716`, no espaço "Piloto operação assistida" e só com dados de teste. O modo ficou em `deterministic` do começo ao fim: `costMicros=0` nos desfechos registrados. Nenhum código foi alterado durante a conferência.

## Resultado

| Item                           | Resultado                                                                                                                                         |
| ------------------------------ | ------------------------------------------------------------------------------------------------------------------------------------------------- |
| #275.3, com resposta de teste  | Conferido, com duas ressalvas: o ajuste assistido de regra não cabe no processo criado por descrição, e o fluxo com fornecedor real não foi feito |
| #275.5                         | Conferido                                                                                                                                         |
| #282.3                         | Conferido, com um defeito de tela (achado 1)                                                                                                      |
| #383, aviso com o nome do dado | Conferido no uso real                                                                                                                             |

## Preparo

- 17:43: Floci no ar. As duas funções estavam em `deterministic`, e o SSM não tinha o parâmetro `inference`.
- 17:52 e 17:54: `assistance` e `assistance-consumer` implantados pela worktree `GH-275-chave`.
- 17:57: o painel falhou pela worktree, porque o estado do Terraform só existe no checkout principal. Nenhum recurso foi criado.
- 18:14: painel implantado pela sessão jarvis, do checkout principal.

## #275.3: o fluxo inteiro

Processo `Conferencia da chave myc2ckyn`, quadro com o mesmo nome.

1. 18:15 a 18:18: Ana criou o processo por descrição, respondeu às duas perguntas, escolheu os responsáveis, aplicou e gravou o rascunho (`a1-*`).
2. 18:19: as seis expectativas deram o resultado esperado, e a versão 1 foi publicada (`a2-*`).
3. 18:20: Ana criou o quadro e o vínculo pela tela, abriu o cartão "Comprar cadeiras" e concluiu "Informar pedido" com valor 300 (`a3-*`).
4. 18:21: Bia abriu a tarefa "Compras". O envio foi recusado por demora da API de tarefas (achado 2). A tela guardou o texto e disse que nada foi enviado.
5. 18:23: Bia repetiu e concluiu (`a4-tarefa-da-bia`). O cartão passou a mostrar "O processo terminou: Concluído." (`a7-cartao-concluido`).

Ressalva: a resposta de teste das regras só atende os identificadores do processo de referência (`n2`, `n3`, `b1`), e um desenho aplicado recebe identificadores novos. Neste processo, "Descrever a regra" devolveu a pergunta genérica. É limite do modo de teste.

## #275.5 e #282.3: desligar a chave

Estado de partida: rascunho com a proposta aceita, versão 1 publicada e o cartão "Comprar monitores" com a tarefa aberta. Os pedidos de regra foram feitos no processo de referência, sem gravar o rascunho dele.

**Proposta pronta, ainda não aplicada** (18:26)

- 18:26:22 pedido aceito; 18:26:37 `ready`; 18:26:51 chave desligada.
- Ao clicar em Aplicar: leitura recusada com 409, aviso "A operação assistida está desligada neste espaço." e a condição continuou em 700 (`a5-*`).

**Pedido ainda sendo gerado** (18:33)

- 18:33:28 pedido `pending`. Ao salvar, a tela avisou: "Há 1 pedido em andamento. Desligar encerra o que ainda não tem resposta." (`a6-2`).
- 18:33:31 chave desligada. O pedido passou a responder 409, e nenhuma proposta apareceu.
- 18:33:52 pedido novo, de uma tela já aberta: recusado com 409 e o mesmo aviso (`a6-5`).
- Com a chave desligada, o editor não mostra "Descrever a regra" nem "Descrever processo" (`a6-6`).
- 18:34:10 chave religada. Os dois pedidos continuam inválidos (`expired`).

**Antes (18:33:18) e depois (18:34:05)**: todas as leituras responderam 200. O conteúdo é o SHA-256 da resposta, nos 16 primeiros caracteres.

| O quê                              | Revisão            | Antes              | Depois             |
| ---------------------------------- | ------------------ | ------------------ | ------------------ |
| Rascunho                           | `0086cdc2…`, igual | `f6f9f7d2c31951a7` | `f6f9f7d2c31951a7` |
| Lista de versões                   | não se aplica      | `977140a0d31f1e7f` | `977140a0d31f1e7f` |
| Versão 1 publicada                 | não se aplica      | `9858bcaa363de238` | `9858bcaa363de238` |
| Rascunho do processo de referência | `3487eed3…`, igual | `314f56b497394a20` | `314f56b497394a20` |
| Tarefas do espaço                  | não se aplica      | `de3d85a83b6cf78e` | `de3d85a83b6cf78e` |
| Cartões de "Entrada"               | não se aplica      | `d47160c01f441269` | `d47160c01f441269` |
| Cartões de "Em andamento"          | não se aplica      | `5bd6bb3b250db005` | `5bd6bb3b250db005` |

## #383: o dado que não existe

A resposta de teste sempre cita o dado `valor`. Às 18:35, troquei só na tela a chave do campo Valor para `total`, sem gravar, e pedi a regra. A resposta veio com `failure: unknown_data` e `unknownData: valor`, e a tela mostrou `O dado "valor" não existe.`, o pedido e os dados disponíveis (`a8-dado-inexistente`). O rascunho gravado não mudou.

No log do consumidor, a linha do pedido traz `outcome=unknown_data`, e as medidas `PartsRejected` e `ToolCalls` trazem o motivo. O texto do pedido não aparece no log. O trace não foi conferido.

## Achados

1. **Pedido invalidado continua "Na fila".** Cerca de 20 s depois da recusa, a tela ainda mostrava "Na fila · 27 s", com Pausar, Parar e Cancelar pedido, junto do aviso de que a operação está desligada (`a6-4`). Nada é alterado, mas a pessoa acha que ainda há algo em andamento. Não medi se o contador para sozinho. Corrigido na #385, depois desta conferência (seção abaixo).
2. **Limite de 10 s do BFF na partida a frio.** A leitura da tarefa da Bia passou de 10 s e virou 502 às 18:21:56, enquanto outra instância da API de tarefas subia. Às 18:27, a leitura da sessão também falhou uma vez, e não busquei a causa dessa segunda. As duas passaram na tentativa seguinte.
3. **O aviso da #383 cita a chave, e a lista mostra o rótulo.** Com chave e rótulo parecidos, sai `O dado "valor" não existe.` ao lado de "Informar pedido: Valor". O caso foi provocado, mas pode ocorrer com um fornecedor real.

Os achados 2 e 3 ficam como estão, por decisão da sessão jarvis: o 2 é a partida a frio do ambiente local (decisão 179), e o 3 será visto com a resposta de um modelo real.

## A correção do achado 1 (#385)

- **Onde**: no hook comum `use-suggestion.ts`, e não em cada tela. Vale para a regra, a descrição do processo e a ajuda no campo.
- **Como**: a recusa `assistance_disabled` numa leitura, na retomada, no parar ou no cancelar esquece o pedido e deixa só o aviso, o mesmo estado de um pedido recusado na hora. A outra opção era marcar o pedido como `failed`; ela manteria na tela as partes de uma proposta que não vale mais.
- **Aplicar**: ele relê a proposta por conta própria, e por isso também encerra o pedido quando recebe essa recusa. Antes, o botão continuava na tela (`a5-3`).
- **Retomada**: o pedido guardado na aba é apagado quando a operação está desligada, porque um pedido invalidado não volta.
- **Prova**: testes do hook, do aplicar e da retomada, e o e2e `process-assistance-disabled.spec.ts` com o pedido em andamento e com a proposta pronta. A tela corrigida não foi conferida no Floci.

## O que esta conferência não cobre

- Fornecedor real e chamada paga.
- Duas pessoas de verdade: Ana e Bia são contas de teste, movidas por roteiro.
- Os sinais nos painéis da observabilidade.

## O que ficou no ambiente

- A chave do espaço está ligada, como antes.
- Ficaram o processo, o quadro e os dois cartões de teste; "Comprar monitores" segue com a tarefa aberta.
