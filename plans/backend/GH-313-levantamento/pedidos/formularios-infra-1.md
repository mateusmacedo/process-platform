# Pedido ao devops: rota de lote e o `run` como segundo cliente da conferência (passo D1 do pacote 3), #352

Valem as `regras-comuns.md`, com a worktree `GH-352`. Leia o `desenho-pacote-3.md` (3.3, segurança, observabilidade, implantação e o passo D1), a entrada 95 do `GH-313-relatorio-de-decisoes.md`, o contrato em `../retornos/formularios-lote-1.md`, o ADR 0004, o ADR 0009, o ADR 0054 e o `infra/terraform/AGENTS.md`.

## Arquivos exclusivos

`infra/terraform/**`, `infra/local/**`, os `serverless.yml` de `activity-worker`, `task` e `run`, e os `scripts/` desses três serviços. Nada de Java, Go, OpenAPI ou painel: outro agente edita o Java agora.

## O que entregar

1. O evento da rota `POST /v1/workspaces/{workspaceId}/field-check-batches` na Lambda da conferência, com o prazo que o handler espera.
2. O `run` como segundo cliente de máquina da conferência: cliente próprio no provedor de identidade, segredo próprio e permissão só para ler o dele, no molde do cliente do `task`. Um cliente não pode ler o segredo do outro.
3. As variáveis e os parâmetros SSM que o `run` precisa para chamar a conferência, com os nomes no molde do `task`, e a lista exata deles no retorno, para o backend.
4. O painel e os alertas para as linhas e medidas novas do lote (`field_check_batch` e as medidas `FieldCheckBatch*`), com teste do módulo.
5. Os scripts de smoke cobrindo o lote: aceito, recusado e acima do teto.
6. A ordem de implantação e a volta atrás, se mudarem.

`terraform fmt`, `validate` e `test` são leves e podem rodar. Nada de `apply`, container, deploy ou script de smoke: isso é da conferência final.

Retorno: `../retornos/formularios-infra-1.md`, com as decisões, com opções, o que rodou e o que não foi provado.
