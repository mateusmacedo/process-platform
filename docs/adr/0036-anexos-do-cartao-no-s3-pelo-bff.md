# ADR 0036: Anexos do cartão no S3, pelo BFF

- **Status**: Aceito
- **Data**: 2026-12-04

## Contexto

Hoje o anexo do cartão mora dentro do documento do quadro, em base64, com até 500 KB por arquivo (`MAX_ATTACHMENT_BYTES` em `apps/frontend/backoffice/src/app/(painel)/quadro/model/attachments.ts`). O repasse `/panel-api/*` do BFF tem teto de 5 MiB por pedido e por resposta ([ADR 0023](./0023-api-do-painel-pelo-bff-e-barreira-de-login-no-servidor.md)), e poucos anexos no limite já levam o documento perto dele.

Com o serviço `board` ([ADR 0030](./0030-fronteira-dos-servicos-de-quadros-e-processos.md)), o quadro deixa de ser um documento inteiro e passa a ser gravado por comandos, cartão a cartão, numa tabela DynamoDB, que não é lugar de arquivo. O painel fala com os serviços só pelo BFF, pela própria origem, e o navegador nunca guarda token ([rule `login-required`](../../.agents/rules/login-required.md)).

## Decisão

- O conteúdo dos anexos vai para um **bucket S3** com dono Terraform em L2 (dado que sobrevive ao código, [ADR 0004](./0004-serverless-e-terraform.md)), com `prevent_destroy` e nome e ARN publicados no SSM canônico. O `board` lê o bucket pelo SSM e tem na role só as ações e o ARN de que precisa.
- O envio e a leitura passam pelo BFF e pelo `board`, sempre pela própria origem (`/panel-api/v1/workspaces/{workspaceId}/...`). O `board` confere a permissão do workspace a cada envio e a cada leitura ([ADR 0033](./0033-isolamento-por-workspace-e-autorizacao-nos-servicos.md)). O cartão guarda só os dados do anexo (nome, tipo, tamanho e a chave no bucket), e o envio entra no histórico do cartão.
- O teto continua em 500 KB por anexo, bem abaixo dos 5 MiB do repasse.
- O navegador não recebe URL pré-assinada e não fala com o S3.

Alternativas que ficaram de fora: URL pré-assinada, em que o `board` confere a permissão e o navegador envia e baixa direto do bucket (o navegador falaria com outra origem, o que pede exceção à rule `login-required` e ao ADR 0023, CORS no bucket, e um link vazado vale até expirar); deixar os anexos fora da primeira capacidade do `board` (o quadro perderia uma função que tem hoje).

## Consequências

- **Ganhos**: uma só origem para o painel, permissão conferida a cada leitura e nenhuma exceção às regras de acesso; o documento do quadro deixa de carregar arquivos.
- **Custos e riscos**: o arquivo passa por duas Lambdas, a do BFF e a do `board`, o que pesa em memória, tempo e custo por anexo; o teto de 500 KB limita o uso.
- **Gatilho de revisão**: necessidade real de anexos acima de alguns MiB, que reabre a URL pré-assinada por um ADR novo.
