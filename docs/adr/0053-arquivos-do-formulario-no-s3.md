# ADR 0053: Arquivos do formulário no S3, guardados pelo task

- **Status**: Aceito
- **Data**: 2026-12-23

## Contexto

O formulário de uma etapa pede documentos: contrato, comprovante, foto. Até aqui, a pessoa colava um endereço num campo de texto, e o arquivo ficava fora do processo, sem a permissão nem o histórico dele.

O [ADR 0036](./0036-anexos-do-cartao-no-s3-pelo-bff.md) já resolveu o caso do cartão: bucket cifrado e versionado, envio e download pelo BFF, até 500 KB. O campo do formulário tem diferenças:

- O arquivo é enviado **antes** da decisão. Quem fecha a janela ou troca o arquivo deixa um objeto sem uso.
- O valor do campo viaja no `task.decided.v1`, fica nos dados da execução e é lido por expressões.
- Quem baixa pode não ver a tarefa: acompanha a execução, com `executions:read`.
- A execução migrada tem outro `runId`, e o arquivo dela continua sendo o mesmo.

## Decisão

**O `task` guarda o arquivo e responde por ele.** O bucket é do Terraform, em L2, pelo módulo `s3-bucket`, com nome e ARN no SSM (`task/files-bucket/{name,arn}`). A chave do objeto é `<workspace>/<tarefa>/<arquivo>`. O navegador fala só com o BFF, e a URL pré-assinada continua fora, como no ADR 0036.

**O campo é do tipo `file`.** O desenho declara os tipos aceitos e o tamanho máximo, até 500 KB. Os tipos vêm de um catálogo fechado por extensão (PDF, imagem, documento, planilha e texto); SVG e HTML ficam de fora, porque o navegador os executa. O campo aceita um arquivo só, não tem valor inicial e não entra em tarefa automatizada nem em envio de mensagem. Ele pode ser subcampo de um grupo que se repete, com um arquivo por linha, e o envio diz o grupo e o subcampo.

**O valor é uma referência, montada pelo `task`.** Ao decidir, a pessoa manda o id do arquivo. O `task` confere que ele é desta tarefa e deste campo e grava `{ fileId, taskId, name, mediaType, size }`. O `taskId` na referência acha o arquivo depois da migração. Bucket e chave nunca aparecem nela.

**As expressões e as regras de exibição leem só o nome**, como texto: `etapas.pedido.contrato.endsWith('.pdf')` e `has(formulario.contrato)`.

**O arquivo sem uso vence sozinho.** O envio grava o objeto com a etiqueta `status=pending`, e uma regra de ciclo de vida do S3 apaga o que continua com ela. Ao decidir, o `task` troca a etiqueta dos usados para `kept` **antes** da transação do DynamoDB. S3 e DynamoDB não são transacionais: etiquetar depois faria uma queda apagar, dias depois, um arquivo que a execução usa; etiquetar antes só pode deixar um arquivo sem uso guardado. Os envios que a decisão não usou só voltam a `pending` depois de ela gravar; quando a gravação falha, nada é solto, porque outra decisão pode estar usando o mesmo arquivo.

**O envio é idempotente.** O id do arquivo sai da tarefa, do autor e da `Idempotency-Key`: a repetição devolve o mesmo arquivo, e a mesma chave com outro conteúdo recebe `idempotency_key_reused`. O objeto só é gravado quando ainda não existe (`If-None-Match: *`): uma repetição que chega depois da decisão não troca a etiqueta de um arquivo já usado. O registro do envio vence em 7 dias, e a tarefa aceita até 50 envios.

**Permissões**: envia quem pode concluir a tarefa (`tasks:complete` e as regras de decidir). Baixa quem vê a tarefa (`tasks:read`) ou quem acompanha a execução (`executions:read`), que já lê todos os dados dela. Só o arquivo que está na decisão pode ser baixado; o pendente responde `404`.

**A resolução de um incidente não aceita arquivo.** O `confirm` da tarefa vencida leva valores da API do `run` direto ao interpretador, que não tem como conferir se o arquivo existe. Ele recusa valor de arquivo, e o caminho é reabrir a tarefa.

**O arquivo usado fica enquanto os dados da execução ficarem.** Não há expurgo da execução ([ADR 0046](./0046-exclusao-de-workspace-e-evento-do-access.md)), e apagar só o arquivo deixaria uma referência quebrada no histórico.

Alternativas que ficaram de fora:

- **Referência como texto**: o contrato não mudaria, mas o histórico e as expressões mostrariam um código.
- **Download pelo `run`**: um salto a mais, com o arquivo longe do dono.
- **Limpeza por código, com varredura ou stream**: mais uma função e mais permissões, para o que a regra do S3 faz.
- **Chave por tarefa e campo, sem id de arquivo**: a troca não deixaria sobra, mas um envio simultâneo poderia trocar o conteúdo de uma decisão já tomada.
- **Aceitar o tipo declarado pelo navegador**: ele não garante nada; a extensão também não prova o conteúdo, e por isso o download sai sempre como `application/octet-stream`, com `nosniff`.

## Consequências

- **Ganhos**: o documento fica no processo, com a permissão e o histórico dele; o que não foi usado some sem código próprio.
- **Custos e riscos**:
  - Uma decisão recusada, numa tarefa que ninguém decide de novo, deixa um arquivo guardado sem uso. É raro, e do tipo que o ADR 0036 já aceita.
  - Não há antivírus. O download seguro protege o navegador, e não a máquina de quem abre o arquivo.
  - O nome do arquivo vai no `task.decided.v1` e chega aos webhooks do `integration`, como os textos do formulário.
  - O contrato `v1` passa a levar um objeto como valor, com produtor e consumidores mudando juntos, como o [ADR 0041](./0041-listas-laco-declarado-e-para-cada.md) fez com a lista e o grupo.
- **Gatilho de revisão**: arquivo acima de 500 KB, mais de um arquivo por campo, exigência de antivírus ou uma política de expurgo da execução.
