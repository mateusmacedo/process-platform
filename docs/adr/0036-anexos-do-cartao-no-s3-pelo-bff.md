# ADR 0036: Anexos do cartão no S3, pelo BFF

- **Status**: Aceito
- **Data**: 2026-12-04

## Contexto

Hoje o anexo do cartão mora dentro do documento do quadro, em base64, com até 500 KB por arquivo (`MAX_ATTACHMENT_BYTES` em `apps/frontend/backoffice/src/app/(painel)/quadro/model/attachments.ts`). O repasse `/panel-api/*` do BFF tem teto de 5 MiB por pedido e por resposta ([ADR 0023](./0023-api-do-painel-pelo-bff-e-barreira-de-login-no-servidor.md)), e poucos anexos no limite já levam o documento perto dele.

Com o serviço `board` ([ADR 0030](./0030-fronteira-dos-servicos-de-quadros-e-processos.md)), o quadro deixa de ser um documento inteiro e passa a ser gravado por comandos, cartão a cartão, numa tabela DynamoDB, que não é lugar de arquivo. O painel fala com os serviços só pelo BFF, pela própria origem, e o navegador nunca guarda token ([rule `login-required`](../../.agents/rules/login-required.md)).

## Decisão

- O conteúdo dos anexos vai para um **bucket S3** com dono Terraform em L2 (dado que sobrevive ao código, [ADR 0004](./0004-serverless-e-terraform.md)), pelo módulo `s3-bucket`: cifrado, versionado (o objeto apagado continua recuperável por 30 dias), com acesso público bloqueado, política que só aceita HTTPS e registro de acesso, e nome e ARN publicados no SSM canônico (`board/attachments-bucket/{name,arn}`). A proteção contra exclusão é a da própria API, porque o `prevent_destroy` do Terraform não pode ser desligado por variável: o S3 recusa apagar um bucket com objetos, e só o ambiente local liga o `force_destroy`. O `board` lê o bucket pelo SSM e tem na role só gravar, ler e apagar os objetos dele.
- O envio e a leitura passam pelo BFF e pelo `board`, sempre pela própria origem (`/panel-api/v1/workspaces/{workspaceId}/...`). O `board` confere a permissão do workspace a cada envio e a cada leitura ([ADR 0033](./0033-isolamento-por-workspace-e-autorizacao-nos-servicos.md)). Os dados do anexo (nome, tipo, tamanho, autor e instante) ficam num item da partição do cartão, que só conta os anexos (até 50); o objeto no bucket tem a chave `<workspace>/<cartão>/<anexo>`, que sai dos ids. Anexar e tirar mudam a revisão do cartão e entram no histórico dele (`card.attachment-added.v1` e `card.attachment-removed.v1`, [ADR 0037](./0037-modelo-de-dominio-do-board.md)). Como no painel, o anexo também pode ser um link `http` ou `https`, sem arquivo.
- O S3 não entra na `TransactWriteItems` do DynamoDB. O arquivo é gravado antes do item, depois de conferido que o cartão aceita o anexo, e apagado se a transação falha; ao tirar o anexo, o item sai primeiro e o arquivo depois. Uma queda do serviço entre as duas gravações, ou o S3 fora do ar na hora de apagar, deixa um objeto sem item, que nenhuma leitura alcança e que fica registrado no log.
- O teto continua em 500 KB por anexo (`413 attachment_too_large`), bem abaixo dos 5 MiB do repasse: o arquivo chega em base64 dentro do JSON, cerca de 683 KB no teto.
- O arquivo sai sempre como `application/octet-stream`, com `Content-Disposition: attachment` e o nome dele, `X-Content-Type-Options: nosniff` e `Cache-Control: no-store`: o navegador baixa e nunca abre o arquivo na origem do painel, e nenhum cache guarda o que a permissão pode deixar de autorizar.
- O navegador não recebe URL pré-assinada e não fala com o S3.

Alternativas que ficaram de fora: URL pré-assinada, em que o `board` confere a permissão e o navegador envia e baixa direto do bucket (o navegador falaria com outra origem, o que pede exceção à rule `login-required` e ao ADR 0023, CORS no bucket, e um link vazado vale até expirar); deixar os anexos fora da primeira capacidade do `board` (o quadro perderia uma função que tem hoje).

## Consequências

- **Ganhos**: uma só origem para o painel, permissão conferida a cada leitura e nenhuma exceção às regras de acesso; o documento do quadro deixa de carregar arquivos.
- **Custos e riscos**: o arquivo passa por duas Lambdas, a do BFF e a do `board`, o que pesa em memória, tempo e custo por anexo; o teto de 500 KB limita o uso; o objeto sem item, raro, ocupa o bucket até uma limpeza.
- O arquivo de um campo do formulário segue estas mesmas regras de bucket, envio e download, com dono e ciclo de vida próprios ([ADR 0053](./0053-arquivos-do-formulario-no-s3.md)).
- **Gatilho de revisão**: necessidade real de anexos acima de alguns MiB, que reabre a URL pré-assinada por um ADR novo; objetos sem item que apareçam de fato, que pedem a varredura do bucket contra a tabela ou a remoção do objeto pelo consumidor do stream do `board`, a partir do fato do anexo que saiu.
