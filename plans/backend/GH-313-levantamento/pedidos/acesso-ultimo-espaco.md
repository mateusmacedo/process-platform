# Pedido: os últimos espaços da pessoa no `access` e no BFF (#365)

Leia antes `acesso-regras.md`, `regras-comuns.md`, `desenho-espaco-ativo.md` (D5 e D7), `desenho-acesso.md` (seções 1 a 3) e as entradas 17, 18, 49, 50 e 60 do relatório da worktree GH-322.

## O que a pessoa ganha

Ao entrar em qualquer navegador, o painel abre no último espaço que ela usou.

## O que entregar

- `GET /me` devolve `recentWorkspaceIds`, do mais novo ao mais antigo, até 5, só os que a pessoa ainda alcança.
- `PUT /me/recent-workspaces/{workspaceId}` com `Idempotency-Key`, `204`; `404 not_found` para o espaço que ela não alcança, igual ao inexistente. Repetir com a mesma chave não reordena de novo depois de outra troca.
- A lista mora num item próprio da pessoa e não disputa a versão do agregado. Duas abas gravando ao mesmo tempo não perdem um espaço da lista nem passam de 5.
- Espaço excluído e pessoa removida do espaço somem da leitura.
- O BFF repassa a rota e leva a lista em `GET /auth/session`.
- Observabilidade no padrão do vizinho: recusa contada, repetição na linha que já existe, sem identificador de pessoa em medida.

## Quem faz o quê

- **qa** primeiro: testes vermelhos em `access{,/core}/src/test` (os do BFF já vêm no `../retornos/acesso-qa-6.md`). Retorno em `../retornos/recentes-qa.md`.
- **backend** depois: `access{,/core}/src/main`, o `openapi.yaml` e o BFF. Retorno em `../retornos/recentes-backend.md`.

Gradle quem roda é quem orquestra; o `go test` do BFF pode, pelo `heavy-run`. Permissão nova no DynamoDB, se precisar, vai no retorno para o devops.

## Para o backend, depois do qa

- Assinaturas, contrato do adaptador e linhas de log: `../retornos/recentes-qa.md`. As seis decisões do qa estão aceitas.
- O nome no caminho é `{id}`: `PUT /me/recent-workspaces/{id}`, pela convenção do `access/AGENTS.md`. Os testes já foram trocados. Confira o que o `RequestCapture` leva ao log nesta rota.
- O `openapi.yaml` sai do Gradle: escreva as anotações, e quem orquestra gera o arquivo. A rota do BFF entra agora, e o teste dela contra o contrato espera a geração.
- A pessoa removida da plataforma: diga no retorno se o item dela fica órfão e o que a remoção já apaga hoje.
