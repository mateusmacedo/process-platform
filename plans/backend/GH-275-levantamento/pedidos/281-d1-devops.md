# D1 (#281, devops): configuração e observabilidade de "Explicar caminho"

Leia `../desenho-ajuda-e-piloto.md` inteiro (a parte 6 manda), `regras-comuns.md`, a entrada 125 do relatório `../../GH-275-relatorio-de-decisoes.md` (decisões M1 e seguintes da parte 6) e, no `apps/backend`, as rules `services-java` e `services-errors`. A worktree é a GH-279.

Leia também `../retornos/backend-281b1a.md` e, quando existir, `../retornos/backend-281b1.md` (nomes finais).

**Arquivos**: `apps/backend/assistance/serverless.yml`, `infra/**`.

**Fazer**: endereços do `board`, do `run` e do `task` pelo SSM, como os que já existem; painel e lista de medidas do `observability-stack` com os sinais novos. Nenhuma permissão IAM além das que a leitura por HTTP exige.

`terraform fmt`, `validate` e `test` do módulo, um por vez.

**Retorno**: `../retornos/devops-281d1.md`.
