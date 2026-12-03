# ADR 0028: Retirada do motor e do localStorage do painel por etapas

- **Status**: Aceito
- **Data**: 2026-12-01

## Contexto

O painel `apps/frontend/backoffice` executa hoje o motor de processos no navegador e guarda os dados no `localStorage`. O [ADR 0018](./0018-contrato-openapi-e-mock-da-api-do-backoffice.md) (seção "Painel") e o [ADR 0023](./0023-api-do-painel-pelo-bff-e-barreira-de-login-no-servidor.md) definiram dois modos: com `NEXT_PUBLIC_PANEL_API=on`, o painel usa a API pelo BFF; sem a flag, continua no `localStorage`. O `AGENTS.md` do painel (seção "API do painel") exige que os dois modos continuem funcionando.

Com o backend de processos assumindo as regras ([ADR 0027](./0027-linguagens-do-backend-de-processos.md)), manter os dois modos para sempre deixaria duas implementações de cada regra, uma no navegador e outra no backend, e a do navegador sem uso real.

## Decisão

- O motor de processos e o modo `localStorage` do painel são retirados **por etapas**. Quando o backend assume uma capacidade, o painel deixa de executar aquela regra e passa a só chamar a API, **na mesma entrega**, com a tela ligada ao backend ([rule `frontend-delivery`](../../.agents/rules/frontend-delivery.md)).
- Este ADR substitui o trecho dos dois modos do ADR 0018 (seção "Painel") e do ADR 0023 (a flag `NEXT_PUBLIC_PANEL_API` como chave entre API e `localStorage`) **quando as duas primeiras capacidades do backend de processos estiverem concluídas**: quadros e cartões, e modelagem e publicação de processos. Até lá, os dois ADRs continuam valendo como estão.
- Nessa entrega mudam juntos: a regra dos dois modos do `AGENTS.md` do painel, a flag `NEXT_PUBLIC_PANEL_API`, o `panel-api-relay` do e2e e o mock da API do painel.
- O código removido fica no histórico do git.

## Consequências

- **Ganhos**: cada capacidade tem uma fonte de verdade só, no backend; o painel fica mais simples a cada entrega, e os testes deixam de cobrir duas implementações da mesma regra.
- **Custos e riscos**: o uso do painel sem backend (dados só no navegador) deixa de existir. Durante a transição, parte das capacidades está no backend e parte no painel, e cada entrega precisa deixar claro o que mudou de lado. O e2e e o mock mudam junto com as entregas.
- **Gatilho de revisão**: necessidade de usar o painel sem rede ou sem backend.
