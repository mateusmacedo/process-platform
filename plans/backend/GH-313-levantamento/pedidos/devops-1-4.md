# Pedido ao devops: pacote 1, passos 1.4 e 1.5 (destinos do evento e checagem)

Objetivo: a exclusão de um espaço chegar a `integration`, `board` e `run`, os consumidores poderem consultar a situação do espaço no `access`, e a esteira reprovar o serviço novo que se esquecer disso.

Valem as `regras-comuns.md`. Leia o `../desenho-pacote-1.md` inteiro, com atenção às seções da fila, dos consumidores e à 7 (linhas 1.4 e 1.5, que dão a lista exclusiva de arquivos), o `../retornos/backend-1-0.md` e as entradas 20 a 24 do `../../GH-313-relatorio-de-decisoes.md`.

## Fazer

1. **1.4, destinos e permissões**: as regras do barramento, a permissão de envio às filas, o escopo `workspaces.status` e os clients de máquina, com o teste do módulo.
2. **Variáveis novas**: `ACCESS_MACHINE_CLIENT_IDS` no lugar de `ACCESS_MACHINE_CLIENT_ID`, e, em `board/consumer`, `integration` e `integration/consumer`, as de endereço do `access`, do provedor, do client e do segredo, com os nomes do retorno do backend. Elas não têm valor padrão: sem elas a aplicação não sobe. O segredo vai por ARN, nunca por valor.
3. **Permissões mínimas**: cada papel lê só o segredo do próprio client, sem `*`.
4. **Ordem da implantação**: diga no retorno em que ordem aplicar e implantar para o ambiente local não ficar com metade da mudança, e como voltar atrás.
5. **1.5, checagem**: `tools/ai/check-workspace-deletion.mjs` e o spec, no padrão do `check-floci-only`. Serviço com função agendada, entrada de máquina ou saída para fora, sem consumo da exclusão, reprova. O spec tem um caso que reprova e um que aprova. Case a chave do evento, e não a permissão de envio à fila.
6. **Smoke** `access/scripts/smoke-workspace-deletion.sh`: escreva, sem rodar.

Não mexa em `build.gradle`, travas nem `application.properties`. Os documentos da raiz ficam para o passo 1.7.

## Conferência e retorno

`terraform fmt`, `validate` e `test`, o spec da checagem num arquivo só do Vitest pelo `heavy-run`, `node tools/ai/check-floci-only.mjs` e `bash tools/lint-actions.sh`. Não aplique Terraform, não implante e não suba container. A checagem nova pode reprovar o repositório até o passo 1.3: diga quais serviços ela acusa hoje. Retorno em `../retornos/devops-1-4.md`.
