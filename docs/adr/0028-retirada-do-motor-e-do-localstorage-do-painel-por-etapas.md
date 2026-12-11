# ADR 0028: Retirada do motor e do localStorage do painel por etapas

- **Status**: Aceito
- **Data**: 2026-12-01

## Contexto

O painel `apps/frontend/backoffice` executava o motor de processos no navegador e guardava os dados no `localStorage`. O [ADR 0018](./0018-contrato-openapi-e-mock-da-api-do-backoffice.md) (seção "Painel") e o [ADR 0023](./0023-api-do-painel-pelo-bff-e-barreira-de-login-no-servidor.md) definiram dois modos: com `NEXT_PUBLIC_PANEL_API=on`, o painel usava a API pelo BFF; sem a flag, continuava no `localStorage`. O `AGENTS.md` do painel (seção "API do painel") exigia que os dois modos continuassem funcionando.

Com o backend de processos assumindo as regras ([ADR 0027](./0027-linguagens-do-backend-de-processos.md)), manter os dois modos para sempre deixaria duas implementações de cada regra, uma no navegador e outra no backend, e a do navegador sem uso real.

## Decisão

- O motor de processos e o modo `localStorage` do painel são retirados **por etapas**. Quando o backend assume uma capacidade, o painel deixa de executar aquela regra e passa a só chamar a API, **na mesma entrega**, com a tela ligada ao backend ([rule `frontend-delivery`](../../.agents/rules/frontend-delivery.md)).
- Este ADR substitui o trecho dos dois modos do ADR 0018 (seção "Painel") e do ADR 0023 (a flag `NEXT_PUBLIC_PANEL_API` como chave entre API e `localStorage`) **por capacidade**: a parte do quadro, com a capacidade de quadros e cartões, e o resto, com a de modelagem e publicação de processos. As duas estão concluídas: a flag e o modo `localStorage` não existem mais, e o painel só funciona com a API pelo BFF. A execução é a última capacidade: o motor do navegador sai do painel na entrega em que o `run` a assume, e os campos de transição `legacy*` (ver adiante) já saíram do `board` nessa entrega.
- **Mock e flag retirados por etapas**: na capacidade de quadros e cartões, as rotas `/boards` saíram do mock da API do painel (contrato, dados e testes de conformidade), e a flag deixou de valer para o quadro. Na de modelagem e publicação, saiu `/process-definitions` e, com ela, saíram o projeto do mock (`apps/frontend/backoffice-mock`), o `panel-api-relay` do e2e, a flag e a regra dos dois modos do `AGENTS.md` do painel. Não existe mais mock HTTP da API do painel: o contrato de cada capacidade é o OpenAPI do serviço dono, e o mock nunca respondeu por uma rota que já tinha serviço real.
- **Execuções do navegador até o `run`**: enquanto o `run` não existia, o serviço `board` ([ADR 0030](./0030-fronteira-dos-servicos-de-quadros-e-processos.md)) guardou campos de transição opacos, `legacyProcess` (até 128 KB) e `legacyStepOf` (até 4 KB) no cartão e `legacyBindings` (até 256 KB) no quadro, como objetos JSON sem regra no backend, gravados por comandos próprios (`PUT` e `DELETE` em `.../legacy-process`, `.../legacy-step-of` e `.../legacy-bindings`) e devolvidos nas leituras, para o motor do navegador ler e gravar. Com o `run` assumindo a execução, os campos saíram do `board` (contrato, rotas, persistência e a lista de rotas do BFF); o painel passa a ler a execução do `run` e as tarefas do `task`. Os atributos gravados nos itens antigos da tabela ficam sem leitura.
- **E2E sem Floci no CI**: o e2e simula no navegador (`page.route`) as rotas do BFF que as telas usam, as do `board` e as do `process`, em memória e com um estado por teste, e cada pedido e cada resposta simulados são conferidos contra o `openapi.yaml` gerado do serviço dono ([ADR 0031](./0031-contratos-entre-linguagens.md)). O CI roda o e2e sem Floci e sem subir mock. O caminho real (BFF, serviço e Floci) fica com uma suíte de integração rodada localmente a cada entrega e com a conferência pela tela. Essa suíte só vira job de CI se o Floci entrar no CI, por decisão própria. No serviço Java, a parte do serviço com o Floci é o teste com a tag `floci`, que o `test` exclui e a task `flociTest` roda (hoje, o `FlociConcurrencyTest` do `board`; rule `services-java`).
- O código removido fica no histórico do git.

Alternativas que ficaram de fora: tirar o mock inteiro de uma vez, no fim da modelagem (o mock descreveria por uma entrega inteira um quadro que já não existe); deixar o processo fora do quadro até o `run` assumir a execução (lacuna de duas entregas); e2e com o serviço em memória ou com o Floci no CI (um adaptador a mais por serviço, ou um CI pesado e a mudança da rule `login-required`).

## Consequências

- **Ganhos**: cada capacidade tem uma fonte de verdade só, no backend; o painel fica mais simples a cada entrega, e os testes deixam de cobrir duas implementações da mesma regra.
- **Custos e riscos**: o uso do painel sem backend (dados só no navegador) deixou de existir. Durante a transição, parte das capacidades está no backend e parte no painel, e cada entrega precisa deixar claro o que mudou de lado. O e2e simula o BFF e os serviços no navegador, conferidos pelo OpenAPI do serviço dono, e por isso não cobre o caminho real entre o BFF e os serviços (ver o gatilho de revisão). Enquanto existiram, os campos de transição guardaram dado que o backend não validava.
- **Gatilho de revisão**: necessidade de usar o painel sem rede ou sem backend, ou de cobrir no CI o caminho real entre o BFF e os serviços.
