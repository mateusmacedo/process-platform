# Pedido ao backend: a chave em toda gravação do `process` (pacote 2, passo A2, parte 1)

Leia antes `regras-comuns.md`, `../desenho-pacote-2.md`, `../retornos/simulacao-qa-1.md`, a entrada 72 do relatório, a lib `packages/idempotency` e o que o `access` fez com ela nesta mesma worktree (núcleo, persistência, entrada REST, medida e linha).

## Fazer

Só a **parte 1**, nas 14 rotas que já gravam. Revisões e conjuntos de exemplo vêm em pedidos seguintes.

1. Chave obrigatória, recibo na mesma transação do efeito e repetição com a primeira resposta e o mesmo `ETag`. O recibo é lido antes do alvo, do `If-Match`, do nome repetido e do envio ao S3; a permissão da pessoa é conferida antes de responder com ele.
2. Use a lib. O `CommandContext` do serviço sai, se nada mais precisar dele. O recibo gravado antes da troca, sem o corpo no resumo, continua sendo reconhecido.
3. Nada de caminho sem chave: `execute` sem chave não fica para trás.
4. O segredo da conexão não entra no recibo, no log nem na medida.
5. Na corrida perdida, o documento e o segredo que a tentativa perdedora criou são apagados; em desfecho desconhecido, nada é apagado, e a limpeza que falha gera linha `WARN`.
6. O contrato (`openapi.yaml`) é regravado pelo build, que eu rodo: escreva as anotações.

O que os testes atuais precisam trocar nas chamadas (assinaturas) é seu também, **só na chamada**, sem mudar o que o teste confere; liste os arquivos no retorno.

Seus arquivos: `apps/backend/process` e `apps/backend/process/core`, menos `build.gradle` e `serverless.yml`. Retorno: `../retornos/simulacao-backend-1.md`.
