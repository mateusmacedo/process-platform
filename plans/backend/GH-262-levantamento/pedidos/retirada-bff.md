# Pedido ao agente `retirada-bff`: o BFF sem o login pela página do provedor

## Objetivo

O login por senha já está na `main`. Retirar do BFF o login por código com a página do provedor e a configuração que o liga, e passar a renovação e o fim da sessão para a API do Cognito. Issue #266 (`gh issue view 266 -R mateusmacedo/process-platform`). O desenho está em `plans/backend/GH-262-login-e-acesso-ao-painel.md` ("Retirada do login antigo") e as decisões 43 a 47 em `plans/backend/GH-262-relatorio-de-decisoes.md`.

## Onde

Worktree `.claude/worktrees/GH-266`, branch `refactor/GH-266-retire-provider-sign-in`. Caminhos absolutos. Sem commit, push nem `git stash`.

**Arquivos seus, e só estes**: `apps/backend/backoffice-bff/**`. Ao mesmo tempo, outro agente trabalha em `apps/frontend/**`, e quem orquestra em `infra`, `docs`, `plans`, `.agents` e nos roteiros dos outros serviços. O que você precisar fora da sua lista vai no retorno.

## Leia antes

`AGENTS.md` da raiz e de `apps/backend`; rules `services-bff`, `services-go`, `services-errors`, `error-handling` e `observability-delivery`; skills `skill-go`, `skill-go-http-patterns` e `skill-go-testing`; o guia `docs/guides/observabilidade-de-recurso-novo.md`. O padrão do adaptador é o que já existe em `internal/cognito` (`provider.go`, `refusals.go` e os testes).

## O que fazer

1. **Portas do núcleo**: a `IdentityProvider` de hoje se divide em duas, na língua do domínio:
   - uma que renova (`Refresh`) e revoga (`Revoke`) a sessão, implementada em `internal/cognito` com `GetTokensFromRefreshToken` e `RevokeToken`, com `ClientSecret` (e não `SecretHash`);
   - uma que confere o ID token (`Identify`), implementada em `internal/oidc`, que fica só com isso: assinatura, emissor, client e validade, com o `OIDC_BACKCHANNEL_BASE_URL` como hoje.
2. **Erros da renovação**, com teste dos dois lados:
   - encerra a sessão (`core.ErrUnauthenticated`): token vencido, revogado ou de outro client (`NotAuthorizedException`, menos a do segredo do client errado, que é configuração), pessoa apagada (`UserNotFoundException`) e pessoa desativada;
   - mantém a sessão e devolve falha: limite de pedidos, falha do provedor, prazo e rede;
   - a mensagem de erro nunca leva o token. Use o `unexpected` que já existe.
   - a renovação sem rotação devolve só o access token e o ID token; o refresh token de antes continua (`keepingRefreshToken`).
   - renovar pode repetir (a rotação está desligada); revogar também, porque repetir não muda o resultado. Diga isso num `WHY:` curto acima da declaração, e cubra no teste que já existe das retentativas.
3. **Retirar**: `GET /auth/login`, `GET /auth/callback`, `StartLogin`, `CompleteLogin`, os tipos da tentativa, o cookie dela, PKCE, os motivos de `?erro=`, `SIGN_IN_MODE` e o modo `provider`, `OIDC_SCOPES`, `OIDC_LOGOUT_URL`, `OIDC_REVOCATION_URL`, o endereço de sair e o que ficar sem uso. `go mod tidy` depois. A checagem do `returnTo` que o login por senha usa continua.
4. **`POST /auth/logout`** responde `204` sem corpo: revoga, apaga os cookies e termina. Provedor fora do ar não impede sair: os cookies são apagados e a falha vai para o log, como hoje.
5. **`GET /auth/sign-in`** responde só `passwordRule`. Mude o `openapi/openapi.yaml` junto. As duas rotas antigas devem responder como rota que não existe; tenha um teste disso.
6. **Observabilidade**: saem os sinais do caminho antigo. Entram, na rota que trata o erro e uma vez só, uma linha para a renovação recusada pelo provedor (`INFO`: a sessão acabou, e isso é rotina) e a falha continua `ERROR`. Quem chega sem cookie não gera linha. O trace das chamadas novas segue o das outras chamadas ao Cognito, e o teste que procura segredo em log, medida e trace passa a procurar também o refresh token.
7. **Configuração e textos do serviço**: `serverless.yml`, `scripts/local-env.sh`, `scripts/smoke-local.sh`, `README.md`. O roteiro que hoje usa `infra/terraform/scripts/cognito-code-login.sh` passa a usar `infra/terraform/scripts/cognito-password-login.sh <e-mail> <senha>`, que imprime o mesmo JSON; quem orquestra o escreve.

## Regras

- Comentário só acima da declaração, nunca no corpo, e só o porquê (`WHY:`, `NOTE:`). Nenhum comentário cita plano ou issue.
- Sem biblioteca nova. Função curta, com complexidade cognitiva até 15; `if x := f(); x != y` só quando `x` é usado depois (regras do Sonar que já reprovaram um PR).
- Teste que cobre o que saiu, sai junto; teste do que fica não muda para passar.
- Exclusão de arquivo com `trash`.

## Validação

Pode rodar, sem a trava: `gofmt -l`, `~/.claude/bin/heavy-run 'go vet ./...'` e `~/.claude/bin/heavy-run 'go test ./... -cover'` dentro do serviço. Mais nada pesado. Espere cada tarefa dentro do seu turno, com tempo limite; encerre o turno só com o retorno final gravado.

## Retorno

Grave em `plans/backend/GH-262-levantamento/retornos/retirada-bff.md`: o que mudou por arquivo, cada decisão (opções, escolhida, porquê), a cobertura medida, o que não foi testado e o que precisa mudar fora da sua lista. Na mensagem final, só um resumo de até 30 linhas.
