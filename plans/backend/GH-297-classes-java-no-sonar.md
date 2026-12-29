# GH-297: classes Java de `packages/` no Sonar e alerta do CodeQL no BFF

Issue: [#297](https://github.com/mateusmacedo/process-platform/issues/297). Decisões: [GH-297-relatorio-de-decisoes.md](./GH-297-relatorio-de-decisoes.md).

## O problema

- A `Análise` entregava ao Sonar só as classes Java de `apps/`. As 12 bibliotecas Java de `packages/` ficavam de fora, e as regras do Java analisavam os serviços sem conhecer esses tipos.
- A mesma busca de pastas estava escrita em três lugares: `ci.yml`, `tools/ci/test-results.sh` e `tools/sonar/analyze-branch.sh`.
- O CodeQL tem um alerta médio aberto desde 07/12/2026 na checagem do `Location` do BFF.

## O que muda

1. **Lista única das classes**: `tools/sonar/java-classes.sh main|test`, usada nos três lugares, com `apps/` e `packages/` e, nos testes, as classes de `testFixtures`.
2. **BFF**: o endereço do serviço sai do `Location` primeiro, e a checagem recusa o caminho que começa com `//` ou `/\`.
3. **Achados novos do Sonar**: os que aparecerem com os tipos reconhecidos são corrigidos no mesmo PR.
4. **Rule `answer-first`**: a pergunta do mantenedor é respondida antes de qualquer outro passo.

## Observabilidade

- **Análise**: o log do job mostra o aviso "Unresolved imports/types" quando falta tipo.
- **BFF**: o `Location` recusado continua fora da resposta, como já era o de outra origem, sem log próprio. Só um serviço da plataforma o envia.

## Como voltar atrás

Reverter o commit de cada parte. Nenhuma muda dado, contrato ou infraestrutura.
