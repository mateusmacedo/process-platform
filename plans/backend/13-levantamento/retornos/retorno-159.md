# Retorno do primeiro passo da parte 4 (#159)

Documento: `tmp/bpmn-13/partes/04-eventos-intermediarios.md` (fora do git), gerado e conferido por `scratchpad/w159/gen159.py`. Nenhum arquivo versionado foi alterado, e nenhum teste, build, branch ou issue foi criado ou rodado.

## Medida

- 150 requisitos: 90 ausentes, 40 parciais, 20 atendidos; nenhum estado mudou.
- Conferido por programa contra a `main` em `8adf06af9`: 365 citações de código (nenhuma diverge), cada requisito em exatamente uma fatia, os 17 casos de execução do índice distribuídos e os caminhos de arquivo existentes.
- 8 fatias, 50 pontos (o plano registra 21).

| Fatia | Tema                                   | Requisitos | Pontos | Depende de                    |
| ----- | -------------------------------------- | ---------: | -----: | ----------------------------- |
| I1    | None de lançamento (marco) e escalação |         17 |      5 | F1, F2                        |
| I2    | Mensagens no fluxo normal              |         22 |      5 | I1, F4                        |
| I3    | Sinais no fluxo normal                 |          9 |      3 | I1, F3                        |
| I4    | Timer com TimerEventDefinition         |         24 |      8 | B2, B3                        |
| I5    | Captura condicional                    |         10 |      5 | B6                            |
| I6    | Link                                   |         31 |     13 | I1, F1                        |
| I7    | Multiple e Parallel Multiple           |         14 |      8 | I2 a I5, B7                   |
| I8    | Fechamento                             |         23 |      3 | I1 a I7; partes 3, 5, 13 e 18 |

## Decisões que só o mantenedor fecha

| Id  | Questão                                                                                            | Recomendada                                                      |
| --- | -------------------------------------------------------------------------------------------------- | ---------------------------------------------------------------- |
| D01 | Erro lançado por evento intermediário no fluxo normal (02:02-143 contra as tabelas do capítulo 10) | Recusar; o erro sai pelo evento de fim                           |
| D07 | Prazo embutido no `wait-event`, que o BPMN não tem                                                 | Manter como extensão, com o símbolo marcado como adaptado        |
| D09 | Link para trás fecha laço sem o bloco Laço                                                         | Não; o link serve de aresta de volta do laço                     |
| D10 | Link combinado com outros gatilhos (lacuna do texto)                                               | Recusar                                                          |
| D18 | Requisitos que só fecham com outras partes                                                         | Manter na parte 4 e marcar atendido quando a dependente entregar |

A parte também depende das respostas da parte 2 para a E10, a E14 e a E20.

Os outros pontos do texto (02:02-154, 10:10-294, 11:11-049, 050, 059 e 062) têm recomendação no documento.

## Achados que afetam outras partes

- O desenho da parte 1 faz a F4 depender só da F1, mas o lançamento intermediário de mensagem usa o `throw-event` criado pela F2.
- Os desenhos das partes 2 e 3 dão nomes diferentes às mesmas classes (`TimerEventDefinition` e `TimerDefinition`; `ConditionalEventDefinition` e `ConditionalDefinition`).
- A recusa de captura sem definição (I1) não pode atingir o `eventName` de hoje antes de a F4 existir, senão os rascunhos atuais deixam de publicar.
- O `waiting` novo (`condition`) exige implantar o painel antes do `run`: o leitor recusa valor desconhecido (`apps/frontend/backoffice/src/shared/api/run-contract-readers.ts:33-41`).

## Limites

- `run-graph.ts` e `auto-layout.ts` do painel não foram lidos (efeito do link sem aresta no visor e no leiaute).
- A F1 está em andamento na worktree `GH-179`, sem commit: nomes citados dela podem mudar.
- Os códigos de recusa e os campos atribuídos às fatias das partes 1 e 2 ainda são desenho.
- Figuras da especificação (inclusive a Table 10.93) foram lidas só pelo texto extraído; a especificação 2.0.2 não foi obtida.
- A migração de execuções (ADR 0049) para versões com as esperas novas não foi conferida.
- A importação e a exportação XML do link (parte 20) não foram desenhadas.
- A ausência dos requisitos veio de busca de termos, leitura dos caminhos citados e das citações da matriz, e não de releitura de todo o código para cada um.
