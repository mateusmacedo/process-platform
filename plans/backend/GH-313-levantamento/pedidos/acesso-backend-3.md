# Pedido ao backend: a repetição respeita a permissão atual (acesso)

Leia antes `acesso-regras.md`, `regras-comuns.md`, `../retornos/acesso-qa-2.md` e, em `.claude/worktrees/GH-322/plans/backend/GH-313-relatorio-de-decisoes.md`, as entradas 53 e 56. Elas mudam o `desenho-acesso.md`, que dizia "a leitura do recibo vem antes de tudo".

## O que entregar

- O recibo com resposta só sai depois da permissão atual, tanto na repetição quanto na releitura da corrida perdida. Os 13 testes do `RevokedPermissionReplayTest` que falham hoje ficam verdes, e os 5 das exclusões continuam verdes.
- A desativação repetida só refaz os passos no provedor para quem ainda administra a plataforma; para os demais, `204` sem efeito.
- Um lugar só para a regra, para um caso de uso novo não poder esquecê-la: quem usa a chave com resposta é obrigado a dizer qual é a permissão.

## Limites, e por quê

- Só `apps/backend/access/core/src/main` e, se a montagem pedir, `apps/backend/access/src/main`. Um devops trabalha em `infra/`, `scripts/` e `README.md`.
- Você não altera teste. O que a entrada 56 pede e ainda não tem teste, descreva no retorno para o qa.
- Gradle quem roda é quem orquestra.

Retorno: `../retornos/acesso-backend-3.md`.
