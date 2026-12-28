# Pedido ao agente `acesso`: o `access` deixa de depender do `userInfo`

## Objetivo

O login passa a ser feito pelo BFF com a API do Cognito. O access token desse login só traz o escopo `aws.cognito.signin.user.admin`, e na AWS o `userInfo` o recusa. Hoje o `access` exige o `userInfo` em todo pedido, então ninguém entraria numa conta real. O `access` passa a ler nome e e-mail pela administração do pool, atrás de uma porta do núcleo. Decisão 19 em `plans/backend/GH-262-relatorio-de-decisoes.md`.

## Onde

Worktree `.claude/worktrees/GH-263`, branch `feat/GH-263-panel-sign-in`. Caminhos absolutos. Sem commit, push nem `git stash`.

**Arquivos seus, e só estes**: `apps/backend/access/**`. Outros agentes trabalham ao mesmo tempo em `apps/frontend`, no BFF, em `infra`, `docs` e `plans`.

## Leia antes

`AGENTS.md` da raiz, de `apps/backend` e do `access`; as rules `services-java`, `services-errors` e `services-bff` (`apps/backend/.agents/rules/`), `error-handling`, `testing-conventions` e `observability-delivery` (`.agents/rules/`); `docs/adr/0021-*.md` e `docs/adr/0033-*.md`.

## O que construir

1. **Porta** no núcleo para ler o perfil da pessoa pela identidade externa, separada da porta de administração, e o adaptador do Cognito com `AdminGetUser` pelo `sub` (como as outras operações do adaptador fazem), com o prazo que já existe e a mesma tradução de falha (`identity_unavailable`, `identity_not_found`).
2. **`IdentifyPerson`** recebe só a identidade. Pessoa conhecida e ativa: nada de chamada ao provedor. Pessoa desconhecida: lê o perfil e cadastra. A recusa da pessoa desativada continua antes de tudo, e a ativação dos convites continua como é.
3. **`GET /me`** é o único pedido que põe nome e e-mail em dia com o provedor, num caso de uso próprio. Se o provedor falhar e a pessoa já existir, responde com o que está gravado, e a falha fica no log uma vez. Pessoa desconhecida com o provedor fora: erro `identity_unavailable`, sem cadastro com perfil vazio.
4. **Retirar** o `userInfo`: `user-info-required`, `user-info-path`, `ACCESS_OIDC_USERINFO_URL`, o parâmetro `userInfoUrl` do `serverless.yml`, o `UserInfo` do `Caller` e o que o README diz dele.
5. **IAM**: `cognito-idp:AdminGetUser` na role, no mesmo ARN do pool.
6. **Observabilidade**: confira o que a base já registra da chamada nova (log do adaptador, medida, trace) no padrão das operações vizinhas e escreva o que faltar, com teste. Nome e e-mail nunca vão para log, medida nem trace.

## Testes

- Núcleo e adaptador com teste para cada caso acima, inclusive: pedido comum de pessoa conhecida não chama o provedor; `/me` chama uma vez; nome trocado no provedor aparece no `/me`; provedor fora com pessoa conhecida e com desconhecida; duas requisições simultâneas do primeiro acesso cadastram uma pessoa só, se esse teste já existe para o caminho atual.
- Um teste prova que um token só com o escopo `aws.cognito.signin.user.admin` e sem `userInfo` é aceito.
- Os testes que declaram `UserInfo` passam a semear o perfil no provedor falso (`FakeIdentityProvider`). Mude só a preparação deles, e não o que afirmam; se uma afirmação precisar mudar, diga qual e por quê.
- Cobertura do código novo acima de 90% em linhas e ramos.

## Regras de código

- Java formatado pelo Spotless. Comentário só acima da declaração e só para o porquê. Sem citar plano ou issue no código.
- Sem dependência nova: o módulo `cognitoidentityprovider` já está no `access`.
- Exclusão só com `trash`.

## Validação

- Uma vez no fim, pela trava comum e um comando por vez:
  `flock /tmp/claude-1000/process-platform-validation.lock ~/.claude/bin/heavy-run './gradlew --no-daemon :access:spotlessApply :access-core:spotlessApply'`,
  depois `... './gradlew --no-daemon :access-core:test :access:test'`.
  Se algo falhar, leia todas as falhas, corrija de uma vez e rode só o que falhou. Pode esperar a vez por muito tempo: use `run_in_background` ou `timeout` grande e acompanhe até o fim no mesmo turno.
- Não suba nem pare nada no Floci e não faça deploy.
- Espere tarefas dentro do seu turno, por comando bloqueante com tempo limite; encerre o turno só com o retorno final gravado.

## Retorno

Grave em `.claude/worktrees/GH-263/plans/backend/GH-262-levantamento/retornos/acesso.md`: o que mudou, os arquivos, cada decisão com opções, escolhida e porquê, os testes que passaram e o que não foi testado. Na mensagem final, só um resumo de até 40 linhas com o caminho do arquivo.
