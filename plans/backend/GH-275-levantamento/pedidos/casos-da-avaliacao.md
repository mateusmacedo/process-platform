# Pedido: os casos que faltam na avaliação dos modelos (31/12/2026)

Issue #374, passo 2.6 da entrega GH-275. As regras comuns são as de [implementar-374.md](./implementar-374.md), inteiras.

## Por que

O desenho (`GH-275-levantamento/desenho-adaptadores.md`, seções 4.1 e 4.2) pede 14 casos de `describeProcess`, e só o D-01 existe. A tabela que o mantenedor vai usar para escolher o modelo depende deles: descrever o processo é o recurso principal. A intenção `editDeadline` nasceu depois do desenho e também chama o modelo, então precisa dos casos dela.

## O que entregar

- **D-02 a D-14**, 13 casos de `describeProcess`, com dados sintéticos e em português natural, como uma pessoa de negócio escreveria. O conjunto cobre, no mínimo:
  - a fronteira de R$ 1.000 com "acima de" e com "a partir de", em dois casos separados, cada um com o operador e o valor exatos;
  - sequência simples, sem decisão;
  - decisão com três caminhos;
  - aprovação com reprovação que devolve para correção, se o contrato aceitar o ciclo; se não aceitar, o caso prova o que o contrato manda fazer;
  - formulário com campos de tipos diferentes, obrigatórios e com opções;
  - condição sobre um campo de um passo anterior;
  - responsável citado por papel;
  - prazo citado no texto, se a intenção aceitar a operação;
  - texto longo, com informação irrelevante no meio;
  - texto curto que já basta para um desenho;
  - pedido sobre um desenho que já existe, com blocos a manter;
  - exceção ou cancelamento descrito em linguagem comum.
- **P-01 a P-05**, 5 casos de `editDeadline`: prazo em horas, em dias, em dias úteis se o contrato os distingue, texto sem número (espera pergunta) e texto que cita um prazo e uma regra que não é prazo (só o prazo muda).
- Cada caso com o `script` que o determinístico segue, satisfatível pela conferência real em `EvaluationCasesTest`, e com `expect` que compara estrutura, e não texto livre.
- O `expect` aceita só o que o texto manda. Quando mais de um desenho é correto, ele confere o que todos os corretos têm em comum, e o retorno diz o que ficou solto e por quê. Um caso que um modelo bom reprovaria por escolha legítima está errado.

## Arquivos

Só estes, exclusivos:

- `apps/backend/assistance/consumer/src/test/resources/evaluation/cases/D-*.json`, `P-*.json` e desenhos de apoio novos em `evaluation/`;
- `EvaluationCase.java`, `EvaluationCases.java`, `EvaluationCasesTest.java`, `EvaluationDesigns.java` e `EvaluationOutcome.java`, em `consumer/src/test/java/.../evaluation/`, só se o formato precisar de algo que não tem.

Quem orquestra edita, ao mesmo tempo, `EvaluationCheck.java`, `EvaluationCheckTest.java`, `SpendLedger*.java`, `LedgerReservations.java`, `ModelEvaluation.java`, `EvaluationReport*.java`, `EvaluationSelection*.java`, `build.gradle` e o guia: não toque neles. Se um caso precisar de uma conferência que não existe, escreva no retorno qual, e não contorne.

## Restrições

- Nenhuma chamada a fornecedor, nenhuma leitura de segredo e nenhum dado real.
- Não rode Gradle nem compile Java por outro caminho: quem orquestra roda. Motivo: resultado obtido por fora já divergiu do Gradle neste projeto. Confira o JSON com `biome check` pelo `heavy-run`.
- Leia o contrato na fonte (`ProposalContract`, `OperationType`, as ferramentas do laço e a conferência das partes) antes de escrever cada `script`: a ordem das chamadas e as referências precisam ser as que a conferência aceita.
- O retorno lista, por caso, o texto, o que ele prova, o que ficou solto e as dúvidas sobre a conferência, além de cada decisão com as opções.
- Se esbarrar numa restrição, pare aquela parte e diga o que precisa.
