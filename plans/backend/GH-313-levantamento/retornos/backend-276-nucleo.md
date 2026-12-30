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
