# Pedido ao backend: os cinco serviços dizem o que o acesso respondeu (passo 3)

Leia antes `acesso-regras.md`, `regras-comuns.md`, as seções 4.1, 4.2 e 6 do `desenho-acesso.md`, os retornos `../retornos/acesso-qa-3.md` e `../retornos/acesso-qa-4.md` e as entradas 58 e 59 de `../../../../../GH-322/plans/backend/GH-313-relatorio-de-decisoes.md` (a worktree vizinha, só leitura).

## O que entregar

- Em `packages/rest-errors`, a tradução única, com a assinatura proposta pelo qa, e a repetição da #332 intacta.
- Os cinco `AccessGrants` e os dois `AccessPeople` (`board` e `task`) sobre ela. `403` com corpo ilegível é `403 forbidden`.
- A medida `AccessUnavailable` e a linha de log da seção 6, uma vez por falha, sem token nem corpo.
- O `openapi.yaml` dos cinco: `401`, `403` e `503 access_unavailable` nas rotas que consultam o acesso.
- No `access`, a linha do passo pulado na desativação repetida (entrada 58), escrita na entrada REST.
- O que a seção 4.2 manda para os consumidores de fila, no que couber sem mudar o contrato de mensagens; o que não couber, diga.

Prontos quando os vermelhos listados nos dois retornos ficam verdes sem mudar teste.

## Limites, e por quê

- `packages/rest-errors/src/main`, `packages/outbox/src/main` (só a constante da medida), `src/main` e `openapi` dos cinco serviços, e `apps/backend/access` só para a linha do passo pulado.
- Você não altera teste: se um estiver errado, diga qual e por quê.
- Gradle quem roda é quem orquestra.

## Retorno

`../retornos/acesso-backend-4.md`: arquivos, decisões com opções, escolhida e porquê, o que o qa deve cobrir em `rest-errors`, o que o painel precisa saber (códigos novos), pendências.
