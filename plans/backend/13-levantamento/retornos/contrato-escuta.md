# Contrato: os sinais que a execução escuta (`signalSubscriptions`)

Formato fechado. Não muda depois deste arquivo.

## Onde aparece

`signalSubscriptions` é um campo de `RunResponse`, logo depois de `activations`. Sai em todo lugar que devolve a execução:

- `GET /v1/workspaces/{workspaceId}/runs/{runId}`;
- as listas que devolvem execuções: do workspace, do cartão e das filhas (`items[]`);
- as respostas das intervenções (cancelar, pausar, retomar).

## Regras

- **Sempre presente, nunca nulo.** Sem escuta, é `[]`: execução gravada antes da escuta, versão de semântica anterior à 4, execução encerrada ou etapa que não escuta sinal. No contrato não é obrigatório (`RunResponse` não tem `required`), então o tipo do painel pode ser opcional.
- **Um item por escuta.** A mesma ativação pode ter vários: a espera dela e uma ou mais bordas, ou uma borda com mais de um sinal.
- `activationId`: a ativação que escuta, o mesmo id de `activations[].activationId`.
- `step`: o endereço da etapa no desenho (`<subprocesso>/<nó>` no canvas interno), o mesmo formato de `activations[].step` e de `stepStates.states`. `stepName`: o nome dela.
- `signalName`: o nome do sinal. `null` é a marca de **qualquer sinal**, e só isso.
- `exception`: `null` quando quem escuta é a **espera da própria etapa**; com objeto, quem escuta é a **borda** presa a ela, com `id` (o id do nó da borda, sem o endereço do subprocesso), `name` e `interrupting` (se ela interrompe a etapa). É o vocabulário que a API já usa para a borda (`exceptions` no formulário da tarefa, `exception` e `exceptionName` nos fatos da linha do tempo).
- Ordem: a das fichas; em cada etapa, a espera dela e depois as bordas, na ordem do desenho.
- **O subprocesso embutido** que tem borda de sinal aparece aqui, mas **não** em `activations` (ele não pede ação, então nunca foi uma ativação da leitura). Por isso a lista é da execução, e não de cada ativação: indexe por `step`, e não procure o `activationId` em `activations` como se sempre existisse.
- Num "para cada", as bordas escutam pela ficha do item aberto mais antigo: há um item por borda, e não um por item da lista.

## OpenAPI (`apps/backend/run/openapi/openapi.yaml`)

Em `components.schemas.RunResponse.properties`, entre `activations` e `stepStates`:

```yaml
activations:
  type: array
  items:
    $ref: '#/components/schemas/RunActivation'
signalSubscriptions:
  type: array
  items:
    $ref: '#/components/schemas/RunSignalSubscription'
stepStates:
  anyOf:
    - $ref: '#/components/schemas/RunStepStates'
    - type: 'null'
```

Em `components.schemas`, os dois esquemas novos:

```yaml
RunSignalSubscription:
  type: object
  properties:
    activationId:
      type: string
    step:
      type: string
    stepName:
      type: string
    signalName:
      type:
        - string
        - 'null'
      description: O nome do sinal; nulo na captura de qualquer sinal
    exception:
      anyOf:
        - $ref: '#/components/schemas/RunStepException'
        - type: 'null'
RunStepException:
  type: object
  properties:
    id:
      type: string
    name:
      type: string
    interrupting:
      type: boolean
```

## Exemplos

Só os campos que importam aqui; o resto da execução não muda.

### A espera da própria etapa

```json
{
  "activations": [
    {
      "activationId": "token-1",
      "taskId": null,
      "step": "n-wait",
      "stepName": "Aguardar parada",
      "waiting": "signal",
      "eventName": null
    }
  ],
  "signalSubscriptions": [
    {
      "activationId": "token-1",
      "step": "n-wait",
      "stepName": "Aguardar parada",
      "signalName": "parada.geral",
      "exception": null
    }
  ]
}
```

### Borda que interrompe

```json
{
  "signalSubscriptions": [
    {
      "activationId": "token-1",
      "step": "n-pay",
      "stepName": "Pagar fornecedor",
      "signalName": "parada.geral",
      "exception": {
        "id": "x-stop",
        "name": "Parada geral",
        "interrupting": true
      }
    }
  ]
}
```

### Borda que não interrompe

```json
{
  "signalSubscriptions": [
    {
      "activationId": "token-1",
      "step": "n-pay",
      "stepName": "Pagar fornecedor",
      "signalName": "lote.fechado",
      "exception": {
        "id": "x-lot",
        "name": "Lote fechado",
        "interrupting": false
      }
    }
  ]
}
```

### Qualquer sinal (na espera e numa borda)

```json
{
  "signalSubscriptions": [
    {
      "activationId": "token-1",
      "step": "n-wait",
      "stepName": "Aguardar qualquer aviso",
      "signalName": null,
      "exception": null
    },
    {
      "activationId": "token-2",
      "step": "n-pay",
      "stepName": "Pagar fornecedor",
      "signalName": null,
      "exception": {
        "id": "x-any",
        "name": "Qualquer aviso",
        "interrupting": false
      }
    }
  ]
}
```

### Borda de um subprocesso embutido, com uma etapa aberta dentro dele

```json
{
  "activations": [
    {
      "activationId": "token-2",
      "taskId": "r-1.token-2",
      "step": "n-sub/n-check",
      "stepName": "Conferir",
      "waiting": "person"
    }
  ],
  "signalSubscriptions": [
    {
      "activationId": "token-1",
      "step": "n-sub",
      "stepName": "Separar pedido",
      "signalName": "parada.geral",
      "exception": {
        "id": "x-stop",
        "name": "Parada geral",
        "interrupting": true
      }
    }
  ]
}
```

### Sem escuta

```json
{ "signalSubscriptions": [] }
```
