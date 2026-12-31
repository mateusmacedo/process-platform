# R7 (#279, devops): observabilidade das regras assistidas

Leia `../desenho-regras-e-teste.md` inteiro, `regras-comuns.md` e a entrada 126 do relatório `../../GH-275-relatorio-de-decisoes.md`. A worktree é a GH-279.

Leia a seção 6 do desenho, `../retornos/backend-279r2.md` (nomes finais das medidas e campos) e o guia `docs/guides/observabilidade-de-recurso-novo.md`.

**Arquivos**: `infra/**` (painel `grafana-dashboard-assistance.json`, alertas e a lista de medidas do teste do `observability-stack`).

**Fazer**: mostrar as recusas novas (`out_of_dialect`, `advanced_expression`), a intenção `editDeadline` e o dado não garantido, no padrão dos gráficos vizinhos, sem dimensão nova de pessoa, espaço ou pedido. Alerta só se o vizinho do mesmo tipo tiver.

Pode rodar `terraform fmt`, `validate` e `test` do módulo, um por vez.

**Retorno**: `../retornos/devops-279r7.md`.
