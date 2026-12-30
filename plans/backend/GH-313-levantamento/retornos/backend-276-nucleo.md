# Retorno do backend: núcleo do `assistance`, passos 1.4.1, 1.4.2 e 1.4.4 (#276)

Worktree `GH-276`, branch `feat/GH-276-assistance-base`. Nada foi compilado nem testado: o pedido deixa o Gradle com quem orquestra.

## Arquivos alterados

Todos em `apps/backend/assistance/core/src/`.

- `main/.../domain/model/`: `SharedDesign`, `ModelInput`, `ModelInstructions`, `ContractFields`, `GuardedApprovals`, `ProposedDesign`, `ProposalReview`, `Proposal`, `ProposalContract`, `ProposalWriter`, `ShapedObject`, `SuggestionReport` e os novos `StepChange` e `ChangedSteps`.
- `main/.../application/service/AnswerSuggestion`.
- `test/...`: `SharedDesignTest`, `GuardedApprovalsTest`, `ProposalReviewTest`, `ProposalTest` e `AnswerSuggestionTest`.

`plans/backend/GH-275-relatorio-de-decisoes.md` aparece alterado na worktree (entrada 75). Não fui eu.

## O que mudou

- **1.4.1:** saem as instruções dos blocos e as descrições dos ramos, nos mesmos blocos e ramos que cada intenção já mandava.
- **1.4.2:** aprovação contornada vira `bypassedApprovals`; aprovação que deixa de ser alcançada continua `approval_removed`.
- **1.4.4:** sem seleção, a proposta muda bloco existente e traz `changedSteps`. Com seleção, nada muda.

## Formato guardado

A persistência não precisa mudar: os dois campos vão dentro de `Proposal.toValues()`, que ela já grava (`SuggestionItems.java:136` e `:143`), e só quando não estão vazios.

```json
{
  "bypassedApprovals": ["diretoria"],
  "changedSteps": [
    {
      "nodeId": "decisao",
      "before": {
        "nodeId": "decisao",
        "kind": "decision",
        "branches": [{ "branchId": "alto", "label": "...", "condition": "..." }]
      },
      "after": {
        "nodeId": "decisao",
        "kind": "decision",
        "branches": [
          {
            "branchId": "alto",
            "label": "...",
            "comparison": {
              "dataNodeId": "pedido",
              "dataKey": "valor",
              "operator": ">",
              "value": "5000"
            }
          }
        ]
      }
    }
  ]
}
```

- `before` e `after` têm a forma do bloco em `ModelInput`, mais o responsável: `assignee` (`kind` e `id`) no `before`.
- No `after`, a regra nova entra em `comparison` e sai `condition` ou `visibleWhen`; o responsável proposto entra em `assigneeText` e sai `assignee`.
- Esses campos não estão na forma enviada ao fornecedor, e a resposta do modelo que os trouxer é recusada como `out_of_contract`.

## Decisões

| Questão                            | Opções                                          | Escolhida e porquê                                                                                                                    | Fonte                               |
| ---------------------------------- | ----------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------- | ----------------------------------- |
| Antes do responsável e da regra    | guardar no recorte; recusar; antes indisponível | Guardar no recorte sem enviar, só sem seleção. Comecei recusando e troquei quando li a entrada                                        | relatório da GH-275, entrada 75     |
| Onde guardar aviso e diferença     | na `Proposal`; na `Suggestion`                  | `Proposal`: a persistência não muda                                                                                                   | `SuggestionItems.java:115` e `:136` |
| `changedSteps` com seleção         | sempre; só sem seleção                          | Só sem seleção, como diz o pedido                                                                                                     | passo 1.4.4 e entrada 71            |
| Instrução ao modelo sobre contorno | manter a proibição; permitir a pedido           | "Só abra um caminho que contorne uma aprovação quando o texto da pessoa pedir": com a proibição, o atalho legítimo não seria proposto | entrada 69                          |
| Alcance das instruções             | ampliar blocos por intenção; só o que já saía   | Só o que já saía; no `editField`, a instrução do próprio bloco                                                                        | entradas 48 e 68                    |
| Observabilidade                    | nada; contar no relatório                       | `SuggestionReport` ganhou `bypassedApprovals` e `changedSteps` (quantidades), com teste                                               | rule `observability-delivery`       |

## Limite a decidir

O "antes" do responsável cobre só `NodeField.ASSIGNEE`. Um bloco que tem só `CANDIDATES` aparece sem responsável antes do `setAssignee`. Opções: guardar também os candidatos no recorte (sem enviar), recusar o `setAssignee` sem seleção em bloco com candidatos, ou aceitar o limite. Decisão de quem orquestra.

## Depende de outros

- **ADR 0065** (`docs/`, fora do meu escopo): o item "O núcleo confere a proposta" ainda diz que ganhar um contorno recusa a proposta. Precisa dizer que vira aviso, e registrar que o recorte guarda responsável e regra no pedido sem seleção, sem enviá-los.
- **API (passo 1.6):** o OpenAPI do serviço precisa descrever `bypassedApprovals` e `changedSteps`. Não achei um OpenAPI do `assistance`.
- **Consumidor:** ao escrever o log e as medidas, usar as duas contagens do `SuggestionReport`. Não achei hoje uso do `SuggestionReport` fora do núcleo.
- **Painel:** o `id` do responsável no `before` é de papel ou pessoa; a tela resolve o nome.

## Comandos do Gradle (pela trava, um por vez)

```bash
./gradlew --no-daemon :assistance-core:spotlessApply
./gradlew --no-daemon :assistance-core:testClasses :assistance-persistence:testClasses :assistance-consumer:testClasses :assistance:testClasses
```

Para investigar falha antes da esteira:

```bash
./gradlew --no-daemon -Pcoverage :assistance-core:test :assistance-core:jacocoTestCoverageVerification
./gradlew --no-daemon :assistance-persistence:test
```

## Não testado

- Compilação, testes, cobertura e formatação.
- A gravação real no DynamoDB com os campos novos: a prova no núcleo é o ida e volta `ofValues(toValues())`.
- O recorte com responsável e `visibleWhen` passando pelo `GraphDocument` da persistência.
- Duas operações sobre o mesmo ramo ou campo na mesma proposta: já era aceito, e o `after` mostra a última.

## Mensagem do team-lead sobre o 1.4.4 (recebida depois do retorno)

Decisão do team-lead, com a mensagem dele como fonte: guardar responsável e `visibleWhen` no recorte sem enviá-los; com seleção, a mudança continua restrita.

| Item                   | Estado                                                                                                                                                                                                                                                                                                                    |
| ---------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 1. Guardar os dois     | Feito. **Separação com nome próprio não feita:** os dois ficam no `Graph` de `SuggestionMaterial.design`, o mesmo que o `ModelInput` lê, e é o `ModelInput` que os filtra. Separar pede componente novo em `SuggestionMaterial`, que a persistência constrói por posição (`SuggestionItems.java:167`), fora do meu escopo |
| 2. Teste por intenção  | Responsável: `neverSharesWhatIsOutsideTheList` e os dois testes sem seleção. `visibleWhen` com valor reconhecível: só `describeProcess` sem seleção; no `editBranch`, o teste confere que a regra não é guardada                                                                                                          |
| 3. "Antes" do recorte  | Feito. Sem responsável ou regra, a chave fica ausente no `before`; não há estado "indisponível"                                                                                                                                                                                                                           |
| 4. Contrato de entrada | O `Graph` traz o responsável (`NodeData.assignee()`); nenhum caso ficou recusado por falta dele                                                                                                                                                                                                                           |
| 5. Log                 | `SuggestionReport` leva só quantidades                                                                                                                                                                                                                                                                                    |

## Acertos do 1.4.4

Nada foi compilado, formatado nem testado; as linhas citadas podem mudar no `spotlessApply`. Caminhos a partir de `apps/backend/assistance/core/src/`, na worktree `GH-276`; `.../` é `dev/processplatform/assistance/core/domain/model/`.

### Arquivos alterados nesta rodada

- `main/java/.../`: `SharedDesign`, `ChangedSteps`, `StepChange` (javadoc) e `ContractFields`.
- `test/java/.../`: `SharedDesignTest` e `ProposalReviewTest`.
- `ModelInput` não mudou nesta rodada.

### 1. Candidatos no "antes"

- O recorte sem seleção guarda `candidates` (`SharedDesign.java:52`). O `before` os traz com `kind`, `id`, `expression` e `sameUnitAs` (`ChangedSteps.java:83`). Lista vazia sai como `[]`, e campo ausente não sai.
- No `after`, o `setAssignee` retira `assignee` e `candidates` e escreve `assigneeText` (`ChangedSteps.java:112-113`).
- Regra: o `process` recusa os dois juntos (`apps/backend/process/core/.../domain/model/CandidateRules.java:47-48`, `candidates-with-assignee`). O `StepBlocks` existe só no `assistance` e não trata de candidatos (só diz quem aceita responsável).
- O modelo não consegue mandar `candidates`: campo fora da forma é recusado (`.../ProposalContract.java:67` aplica a forma, e `packages/inference/.../OutputShape.java:166-169` recusa o campo desconhecido).
- A persistência grava o recorte pelo `GraphDocument` (`packages/assistance-persistence/.../SuggestionItems.java:99` e `:167`), e o `CandidatesDocumentTest` do `process-document` cobre `expression` e `sameUnitAs`. Lista vazia na ida e volta: não conferido.

### 2. Prova do que não sai

- `sendsNothingOfWhatIsOutsideTheListInAnyRequest`: 8 pedidos (`describeProcess` sem seleção, com bloco, ramo e campo; `editBranch` no ramo; `editField` em cada um dos três campos). Procura 26 valores no `toString` do `InferenceRequest` inteiro (instruções, entrada e contrato), montado por `Suggestion.requested(...).modelRequest(...)`. Antes, confere que o desenho do teste tem cada valor. A regra do campo selecionado precisa aparecer, e todo o resto precisa faltar.
- `editBranch` e `editField` sem seleção não existem: `SuggestionSelection.requireFor` os recusa.
- Novos também: `keepsTheCandidatesWithoutSendingThemWhenNothingIsSelected`, `showsTheCandidatesBeforeAndDropsThemWithAnAssignee` e `tellsAnEmptyListOfCandidatesFromNone`.

### 3. Lista do que sai

O `ModelInput` monta o pedido só com campos escolhidos: `stepOf` (`ModelInput.java:98`), `branchesOf` (`:119`) e `fieldsOf` (`:132`) partem de um mapa vazio. Não há cópia com retirada, então não precisou inverter. A separação do recorte por nome próprio não é necessária. A retirada de chaves em `ChangedSteps` age no antes e depois mostrado à pessoa, e não no pedido ao fornecedor.

### Decisões

| Questão                          | Opções                                                                     | Escolhida e porquê                                                                                                                                                                                                                                            | Fonte                                                                     |
| -------------------------------- | -------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------- |
| Regra de exibição no `editField` | a de todos os campos do formulário, como estava; só a do campo selecionado | **Só a do selecionado. Muda o comportamento.** Segue a letra do pedido. A entrada 75 diz "na edição do próprio campo, como já era", e o código mandava a de todos os campos do bloco; se a intenção era manter, reverter é uma linha em `SharedDesign.formOf` | pedido `backend-276-nucleo-2.md`, item 2; relatório da GH-275, entrada 75 |
| Onde cortar as outras regras     | no `ModelInput`; no recorte                                                | No recorte: o que não vai ao modelo nem serve à conferência não é guardado                                                                                                                                                                                    | ADR 0065, "Dados por finalidade"; `ProposalReview` não lê `visibleWhen`   |
| Lista de candidatos vazia        | omitir; escrever `[]`                                                      | Escrever: vazia vale para ninguém, e ausente, para qualquer membro                                                                                                                                                                                            | `plans/backend/GH-275-partes/03-descrever-processo.md:16`                 |

### Depende de outros

- **Painel:** ao aplicar um `setAssignee`, retirar `candidates` do bloco, como já faz o `assigneePatch` do editor (`apps/frontend/backoffice/src/app/(painel)/processos/properties/assignee-field.tsx:137-141`). A tela do antes e depois precisa mostrar os candidatos.
- **ADR 0065:** o registro do recorte sem seleção precisa incluir os candidatos.

### Comandos do Gradle (pela trava, um por vez)

```bash
./gradlew --no-daemon :assistance-core:spotlessApply
./gradlew --no-daemon :assistance-core:testClasses :assistance-persistence:testClasses :assistance-consumer:testClasses :assistance:testClasses
./gradlew --no-daemon -Pcoverage :assistance-core:test :assistance-core:jacocoTestCoverageVerification
```

O último só se for investigar antes da esteira.
