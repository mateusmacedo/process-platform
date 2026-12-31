**Achei uma divergência real, de gravidade média: o diagnóstico de "dado inexistente" não aparece dentro de subprocesso.** Não editei nada no repositório nem rodei testes.

- **Quem produz:** a raiz só recebe o resumo `inner-issues` no nó do subprocesso (`GraphValidator.java:199-214`). Os erros internos, inclusive `rule-condition`, saem em `levels[].issues` (`ValidateProcess.java:101-122`).
- **Quem consome:** `use-data-diagnosis.ts:32` e `:49` leem só `reply.value.issues`, mesmo com o `levelPath` do subprocesso aberto. Com isso, `diagnose-data.ts:72` não acha o nó.
- **O que a pessoa vê:** dentro do subprocesso, o aviso e a troca da referência nunca aparecem, mas o "Simular" continua liberado (`editor-top.tsx:63` usa os problemas do nível).
- **Correção sugerida:** com `levelPath` preenchido, ler `reply.value.levels` pelo caminho e manter o `ValidationIssue`, porque o `ProcessIssue` perde o `code`. O teste deve usar a resposta na forma que o serviço manda.

**Conferido nos dois lados e certo**

- **Intenções:** as cinco batem. `editRule` não existe em nenhum lado.
- **Pedido do `fillField`:** `target`, `base` sem `processId` e texto vazio são aceitos.
- **Partes e falhas:** `explanation.fieldSuggestion.value`, `limitations`, etapas, os 10 tipos de operação e os códigos de falha batem.
- **`explanations` e `resolution`:** nomes e campos nulos batem, e `resolution` sem `validation` é aceito.
- **BFF:** as 9 rotas do relay e os avisos `simulation_verified` e `recheck_blocked`.
- **Gráficos:** nomes e dimensões das medidas de verificação, releitura, explicação e contexto do preenchimento.
- **`run`:** caminhos, ordem das execuções do cartão, ordem da linha do tempo (o `assistance` inverte) e nomes dos campos.
- **`task` e `board`:** parâmetros e campos batem. `step.fields()` sempre vem. A ajuda só existe em `text` e `long-text` dos dois lados.
- **`serverless.yml` da API:** as URLs dos cinco serviços batem com `application.properties`.

**Não conferi**

- A mensagem da fila e o item da tabela ponta a ponta.
- O esquema das ferramentas contra os roteiros do consumidor, incluindo `Answering.java` contra o `serverless.yml` do consumidor.
- IAM e a publicação dos parâmetros SSM.
- As permissões que a tela confere contra `AssistancePermission`.
- `use-task-recheck.ts` e o leitor da simulação (`run-expectations.ts`).
- O rascunho e o restante da versão lidos do `process`.
- As medidas `Suggestion*` antigas e as linhas de log contra as consultas.

Não tenho a ferramenta `SendMessage` nesta sessão, então este texto é o retorno. Cópia em `/tmp/claude-1000/s/323461792268/scratchpad/retorno-contratos-GH279.md`.
