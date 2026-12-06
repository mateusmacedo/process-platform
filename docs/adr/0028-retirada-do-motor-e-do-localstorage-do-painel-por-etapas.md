# ADR 0028: Retirada do motor e do localStorage do painel por etapas

- **Status**: Aceito
- **Data**: 2026-12-01

## Contexto

O painel `apps/frontend/backoffice` executa hoje o motor de processos no navegador e guarda os dados no `localStorage`. O [ADR 0018](./0018-contrato-openapi-e-mock-da-api-do-backoffice.md) (seção "Painel") e o [ADR 0023](./0023-api-do-painel-pelo-bff-e-barreira-de-login-no-servidor.md) definiram dois modos: com `NEXT_PUBLIC_PANEL_API=on`, o painel usa a API pelo BFF; sem a flag, continua no `localStorage`. O `AGENTS.md` do painel (seção "API do painel") exige que os dois modos continuem funcionando.

Com o backend de processos assumindo as regras ([ADR 0027](./0027-linguagens-do-backend-de-processos.md)), manter os dois modos para sempre deixaria duas implementações de cada regra, uma no navegador e outra no backend, e a do navegador sem uso real.

## Decisão

- O motor de processos e o modo `localStorage` do painel são retirados **por etapas**. Quando o backend assume uma capacidade, o painel deixa de executar aquela regra e passa a só chamar a API, **na mesma entrega**, com a tela ligada ao backend ([rule `frontend-delivery`](../../.agents/rules/frontend-delivery.md)).
- Este ADR substitui o trecho dos dois modos do ADR 0018 (seção "Painel") e do ADR 0023 (a flag `NEXT_PUBLIC_PANEL_API` como chave entre API e `localStorage`) **por capacidade**: a parte do quadro quando a capacidade de quadros e cartões estiver concluída, e o resto quando a de modelagem e publicação de processos estiver concluída. Até lá, os dois ADRs continuam valendo para o que ainda não mudou de lado.
- **Mock e flag por etapas**: na capacidade de quadros e cartões, as rotas `/boards` saem do mock da API do painel (contrato, dados e testes de conformidade), e a flag deixa de valer para o quadro. Na de modelagem e publicação, sai `/process-definitions` e, com ela, saem o projeto do mock, o `panel-api-relay` do e2e, a flag e a regra dos dois modos do `AGENTS.md` do painel. O mock nunca responde por uma rota que já tem serviço real.
- **Execuções do navegador até o `run`**: o serviço `board` ([ADR 0030](./0030-fronteira-dos-servicos-de-quadros-e-processos.md)) guarda campos de transição opacos, `legacyProcess` (até 128 KB) e `legacyStepOf` (até 4 KB) no cartão e `legacyBindings` (até 256 KB) no quadro, como objetos JSON sem regra no backend, gravados por comandos próprios (`PUT` e `DELETE` em `.../legacy-process`, `.../legacy-step-of` e `.../legacy-bindings`, com `413 legacy_field_too_large` acima do teto) e devolvidos nas leituras do cartão e do quadro como foram gravados. O motor do navegador continua lendo e gravando neles, e os campos saem quando o `run` assumir a execução.
- **E2E sem Floci no CI**: quando uma rota sai do mock, o e2e passa a simular no navegador (`page.route`) a rota do BFF que a tela usa, e cada resposta simulada é conferida contra o `openapi.yaml` gerado do serviço dono ([ADR 0031](./0031-contratos-entre-linguagens.md)). O caminho real (BFF, serviço e Floci) fica com uma suíte de integração rodada localmente a cada entrega e com a conferência pela tela. Essa suíte só vira job de CI se o Floci entrar no CI, por decisão própria. No serviço Java, a parte do serviço com o Floci é o teste com a tag `floci`, que o `test` exclui e a task `flociTest` roda (hoje, o `FlociConcurrencyTest` do `board`; rule `services-java`).
- O código removido fica no histórico do git.

Alternativas que ficaram de fora: tirar o mock inteiro de uma vez, no fim da modelagem (o mock descreveria por uma entrega inteira um quadro que já não existe); deixar o processo fora do quadro até o `run` assumir a execução (lacuna de duas entregas); e2e com o serviço em memória ou com o Floci no CI (um adaptador a mais por serviço, ou um CI pesado e a mudança da rule `login-required`).

## Consequências

- **Ganhos**: cada capacidade tem uma fonte de verdade só, no backend; o painel fica mais simples a cada entrega, e os testes deixam de cobrir duas implementações da mesma regra.
- **Custos e riscos**: o uso do painel sem backend (dados só no navegador) deixa de existir. Durante a transição, parte das capacidades está no backend e parte no painel, e cada entrega precisa deixar claro o que mudou de lado. O e2e e o mock mudam junto com as entregas, e entre as duas primeiras o e2e convive com duas formas de apoio (a simulação conferida pelo OpenAPI e o relay até o mock). Os campos de transição guardam dado que o backend não valida, até saírem.
- **Gatilho de revisão**: necessidade de usar o painel sem rede ou sem backend, ou de cobrir no CI o caminho real entre o BFF e os serviços.
