# Operação assistida, parte 8 (#392, #393, #394 e #395): instruções sobre o processo aberto

Issues: [#392](https://github.com/mateusmacedo/process-platform/issues/392), [#393](https://github.com/mateusmacedo/process-platform/issues/393), [#394](https://github.com/mateusmacedo/process-platform/issues/394) e [#395](https://github.com/mateusmacedo/process-platform/issues/395) | Mãe: [#275](https://github.com/mateusmacedo/process-platform/issues/275) | Um PR só | Plano geral: [GH-275-operacao-assistida.md](../GH-275-operacao-assistida.md)

O escopo e os critérios de aceite estão nas issues. O piloto (#282) está pausado até esta parte entrar na `main`.

**Limite do escopo** (mantenedor, 02/01/2027): recursos genéricos, para qualquer processo. Nenhum nome de atividade, texto ou caso do piloto entra no código, na instrução do modelo nem nos testes.

## Estado atual, com a evidência (02/01/2027)

- As operações são uma lista fechada, sem remover nem religar (`OperationType`, ADR 0065). `ProposedDesign.connect` recusa a saída ocupada por esse motivo.
- `SuggestionIntent.DESCRIBE_PROCESS` aceita todas as operações (`EnumSet.allOf`): operação nova entraria nela sozinha.
- `ProposalReview` decide por `intent == DESCRIBE_PROCESS` em três pontos: uma regra por alvo, decisões com todos os caminhos e exemplos.
- `GuardedApprovals` já recusa a proposta que tira uma aprovação do caminho e avisa da contornada, comparando o antes e o depois.
- O campo de formulário já é aceito em qualquer bloco com `hasStepFields()`. Falta conferir com teste na aprovação.
- Os desfechos aceitos estão em `NodeField.OUTCOME`, e o nome livre em `OUTCOME_LABEL`.
- `StepBlocks.KINDS` não tem a tarefa automatizada. O catálogo está em `GET /v1/workspaces/{workspaceId}/activity-types` do `process`.
- A API da assistência lê o rascunho com a permissão da pessoa e o guarda no pedido; o consumidor não tem o token dela.
- No painel, a sessão de descrição só nasce com um processo novo. "Papel responsável" é texto livre (`block-fields.tsx`), e a seleção de papéis já existe em `assignee-field.tsx`.

## Desenho

| Ponto           | Escolha                                                                                                                                       |
| --------------- | --------------------------------------------------------------------------------------------------------------------------------------------- |
| Intenção        | Nova, para mudar o processo salvo, com a permissão de editar processos. Descrever processo novo não ganha remover nem religar                 |
| Operações novas | Renomear bloco, religar uma saída, remover bloco, remover ligação, definir desfecho, definir atividade e definir entrada da atividade         |
| Aprovação       | Continua protegida: a proposta que a tira do caminho é recusada, e o contorno é avisado                                                       |
| Catálogo        | Lido pela API no pedido, com a permissão da pessoa, e guardado no material. Vai ao modelo só o nome, o título e as entradas de cada atividade |
| Conexão         | Nunca vai ao modelo. Fica como pendência da pessoa, e a validação do processo impede publicar sem ela                                         |
| Tela            | Botão "Assistência" no editor, painel ao lado do desenho, diferença destacada, aplicar como uma ação só                                       |

## Passos

- [x] 8.1 Núcleo: a intenção, as operações novas, a conferência e o desenho como ficaria. Pronto quando os testes cobrem cada aceite e cada recusa, inclusive aprovação removida e dado que deixa de existir. **Registro (02/01/2027)**: testes do núcleo (917) e da API (215) sem falha; as recusas e a aprovação removida estão em `ChangeProcessReviewTest` e `ActivityReviewTest`.
- [x] 8.2 Catálogo de atividades no pedido: porta, cliente, material gravado e leitura pelo modelo. Pronto quando uma atividade acrescentada só no teste é proposta sem mudar a assistência. **Registro (02/01/2027)**: `ActivityReviewTest` e `ActivityCatalogAdapterTest`, com atividades que só existem no teste.
- [x] 8.3 Contrato: OpenAPI, ferramentas e instruções do modelo, e roteiros do modelo de teste. **Registro (02/01/2027)**: o OpenAPI não mudou, porque a intenção é texto livre; consumidor com 315 testes sem falha.
- [x] 8.4 Painel: assistência no processo aberto, com a prévia do que entra, muda e sai, pedidos seguidos e desfazer em um passo. **Registro (02/01/2027)**: `description/assistance.spec.tsx` e `description/model/materialize-changes.spec.ts`.
- [x] 8.5 Painel: limitações em destaque antes de aplicar, e a conexão como pendência. **Registro (02/01/2027)**: nos mesmos testes: o que ficou de fora e a conexão a escolher.
- [x] 8.6 Painel: "Papel responsável" como seleção, com o valor antigo preservado. **Registro (02/01/2027)**: retorno em `GH-275-levantamento/retornos/papel-395.md`; decisões 218 e 221.
- [x] 8.7 Serviços simulados do e2e e os roteiros no navegador. **Registro (02/01/2027)**: `process-assistance.spec.ts`; a execução é a da esteira do PR.
- [x] 8.8 Casos de avaliação com assuntos variados, ADR 0065, README e guia. **Registro (02/01/2027)**: casos C-01 a C-07 e D-16, ADR 0065, README do painel e guia de quem avalia.
- [ ] 8.9 PR em rascunho, esteira verde, Sonar em A e merge.
- [ ] 8.10 Implantação de todos os serviços juntos no Floci, a partir da `main`, e conferência pela tela. Depois disso, o piloto volta.

## Observabilidade

| Camada     | Vem da base                                                         | O que esta parte escreve                                                                            |
| ---------- | ------------------------------------------------------------------- | --------------------------------------------------------------------------------------------------- |
| API        | Linha `request_completed`, medida e trace do pedido, com a intenção | A intenção nova como valor da dimensão que já existe; a falha ao ler o catálogo, como a do rascunho |
| Consumidor | Medida por ferramenta, motivo da recusa e custo                     | As operações novas entram nas ferramentas conhecidas da medida                                      |
| Painel     | Medidas de proposta vista, aplicada e descartada                    | O valor de ação da nova entrada                                                                     |

Nada do texto da pessoa, das entradas da atividade nem do desenho vai para log, medida ou trace.

## Riscos

| Risco                                                          | Como tratar                                                                             |
| -------------------------------------------------------------- | --------------------------------------------------------------------------------------- |
| A remoção deixa uma condição lendo um dado que não existe mais | A proposta é recusada quando uma regra que fica cita o que sai                          |
| A instrução nova muda o que a descrição de processo responde   | Casos de avaliação novos e uma amostra dos antigos, com o modelo de teste antes do real |
| A avaliação inteira não cabe na parada de gasto atual          | Rodar só casos novos e a amostra; rodada completa é decisão do mantenedor               |
