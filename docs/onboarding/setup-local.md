# Setup do ambiente local

Do clone ao painel rodando em `https://localhost:3000`, dentro do ambiente AWS local. O painel e o BFF rodam como serviços do Floci, e não no host ([ADR 0050](../adr/0050-ambiente-de-desenvolvimento-inteiro-no-floci.md)).

## Pré-requisitos

| Ferramenta               | Versão                | Para quê                                                                                                                                                                                                                             |
| ------------------------ | --------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| **Node.js**              | 24                    | Runtime de desenvolvimento e do CI.                                                                                                                                                                                                  |
| **pnpm**                 | 11 (`packageManager`) | Gerenciador de pacotes. A versão exata está no `package.json`.                                                                                                                                                                       |
| **Git**                  | recente               | Hooks do Lefthook rodam a cada commit e push.                                                                                                                                                                                        |
| **Docker**               | com Compose v2        | Sobe o Floci (ambiente AWS local).                                                                                                                                                                                                   |
| **AWS CLI**              | v2                    | Inspeciona e provisiona recursos no Floci e na AWS.                                                                                                                                                                                  |
| **jq**                   | recente               | Lê JSON nos scripts que rodam na máquina: os smokes dos serviços e da infraestrutura local, a sonda do Floci e a checagem do gate do SonarQube. A sonda usa também o `zip`.                                                          |
| **Go**                   | 1.26 ou superior      | Só para serviços Go (`backoffice-bff`): testes e build do binário da Lambda.                                                                                                                                                         |
| **JDK**                  | 21                    | Só para serviços Java (`access`). O Gradle vem pelo wrapper `./gradlew`. O `@nx/gradle` roda o wrapper para montar o grafo do Nx, e por isso o CI instala o JDK 21 em todo job que chama o `nx`. O build nativo exige também Docker. |
| **Serverless Framework** | v4, com login         | Deploy de serviços serverless. A v4 exige `serverless login` ou a variável `SERVERLESS_ACCESS_KEY`.                                                                                                                                  |

O painel roda no Floci, então o caminho até ele passa por Docker, Terraform 1.11 ou mais novo (requisitos em [`infra/terraform`](../../infra/terraform/README.md)), AWS CLI e jq, e pelo Serverless e o JDK para implantar as APIs que ele usa. O Go só entra nos testes e na Lambda do `backoffice-bff`, porque a imagem dele compila o binário dentro do Docker.

Confira:

```bash
node --version      # v24.x
pnpm --version      # 11.x
docker compose version
aws --version
jq --version
```

## 1. Clonar e instalar

```bash
git clone git@github.com:mateusmacedo/process-platform.git
cd process-platform
pnpm install
```

O `pnpm install` também instala os hooks do Git (Lefthook, no `postinstall`). O pnpm 11 bloqueia scripts de ciclo de vida de dependências por padrão; `pnpm-workspace.yaml` libera só os necessários (`allowBuilds`).

## 2. Variáveis de ambiente

```bash
cp apps/frontend/backoffice/.env.example apps/frontend/backoffice/.env.local
```

Os padrões já servem (`APP_NAME=Backoffice`, `APP_STAGE=local`). Arquivos `.env` e `.env.local` são ignorados pelo git. **Nunca** coloque segredo na configuração do painel: o servidor a entrega ao navegador.

O painel só funciona com a API: o quadro e as definições de processo vivem nos serviços `board` e `process`, e não há variável que a desligue. O painel chama `/panel-api/*` na própria origem, e o `backoffice-bff` leva a chamada ao serviço, então o BFF e os serviços precisam estar no ar (o BFF roda em modo HTTP no ECS do Floci, ao lado do painel, como no passo 4; o passo a passo está na seção "Sessão" do [README do painel](../../apps/frontend/backoffice/README.md#sessão)). A gravação, a releitura e o uso no e2e estão no [guia da API do backoffice](../guides/backoffice-api.md).

## 3. Subir o ambiente AWS local

```bash
pnpm nx up infra-local
```

Detalhes, variáveis e problemas comuns em [Ambiente AWS local com o Floci](./local-aws-floci.md).

O `up` libera ao Floci a montagem da raiz do repositório pelas tarefas do ECS (`FLOCI_SERVICES_ECS_HOST_VOLUME_ROOTS`, preenchida com a raiz que o `git rev-parse --git-common-dir` acha, o que cobre as worktrees em `.claude/worktrees`): é assim que a tarefa do painel enxerga o código. Depois dele, aplique a plataforma e implante as APIs na ordem do [guia de ordem de implantação](../guides/ordem-de-implantacao.md#ambiente-local-floci): o painel só sobe depois delas.

Para entrar no painel com o Floci, a pessoa precisa existir no Cognito local. A primeira pessoa que administra a plataforma nasce sozinha, no `pnpm nx dev backoffice` ([Usuário local](../../apps/backend/backoffice-bff/README.md#usuário-local)), e as demais, pela tela "Pessoas" da administração ou pelo convite do espaço.

O Floci não entrega e-mail: a senha temporária do convite e o código de "Esqueci a senha" ficam na caixa local do SES, em `http://localhost:4566/_aws/ses`. No primeiro acesso, a pessoa entra em `/entrar` com a senha temporária, e o painel pede a senha nova.

## 4. Rodar o painel

O painel e o BFF (modo HTTP) rodam como serviços do ECS do Floci, no env Terraform `backoffice` (L4). Ele lê o endereço de cada API no SSM, então é aplicado **depois** dos deploys das APIs. São dois modos no mesmo endereço, um por vez, e cada comando publica as imagens, troca o modo e confere o resultado:

```bash
pnpm nx dev backoffice            # desenvolvimento: next dev, com hot reload
pnpm nx docker:run backoffice     # produção: a imagem compilada, com duas cópias
```

Trocar de um para o outro não apaga dado. Não existe `next dev` no host.

Abra `https://localhost:3000`. O listener HTTPS do ALB do Floci usa o certificado autoassinado de `localhost` da plataforma: o navegador pede o aceite, ou você importa o certificado (o comando está em [Rede e `FLOCI_HOSTNAME`](../../infra/local/README.md#rede-e-floci_hostname)). O painel abre em `/entrar`: entre com a pessoa criada no passo 3. Depois do login, você deve ver o menu lateral com "Início", o cabeçalho com a escolha de tema e o rodapé com `ambiente local`.

O painel compilado pode ter o CloudFront do Floci na frente, como terá na AWS. É opcional, e pede mais dois comandos depois do `docker:run`:

```bash
pnpm nx run infra-local-edge:apply      # a borda, em https://backoffice.localhost:3000
pnpm nx run infra-local-edge:smoke      # confere a borda e a recusa do acesso direto
pnpm nx run infra-local-edge:destroy    # tira a borda e devolve https://localhost:3000
```

Com a borda no ar, `https://localhost:3000` responde 403, com o endereço certo na mensagem, e o `pnpm nx dev backoffice` recusa subir até o `destroy`. O `https://backoffice.localhost:3000` responde nos dois casos, mas o login de um endereço não vale no outro.

No modo de desenvolvimento, a tarefa monta o repositório da pasta em que você rodou o comando (a worktree em uso), no mesmo caminho do host e com o seu UID:GID, e usa o `node_modules` do `pnpm install` do passo 1. Salvar um arquivo no host recarrega a tela pelo WebSocket `/_next/hmr`. A primeira compilação, com o `.next` vazio, leva de 10 a 25 s.

Os logs ficam no CloudWatch Logs do Floci: `aws logs tail /ecs/backoffice-dev --follow` (painel em desenvolvimento), `aws logs tail /ecs/backoffice --follow` (painel compilado) e `aws logs tail /ecs/backoffice-bff --follow` (BFF), com o `AWS_ENDPOINT_URL` de [Conectar e verificar](../../infra/local/README.md#conectar-e-verificar). Para parar os dois, `pnpm nx run infra-local-backoffice:destroy`; o `local:destroy` já começa por ele.

## 5. Conferir que está tudo certo

```bash
pnpm nx show projects                    # lista os projetos do workspace
pnpm nx run-many -t lint test            # lint e testes unitários
pnpm nx build backoffice                 # build de produção (checa os tipos)
```

Para o e2e, instale o navegador uma vez:

```bash
pnpm exec playwright install chromium
pnpm nx e2e backoffice-e2e          # só Chromium por padrão; todos os browsers: pnpm e2e:full
```

O e2e local não sobe servidor: usa o painel do Floci em `https://backoffice.localhost:3000`, que responde com a borda ou sem ela (com `ignoreHTTPSErrors`, por causa do certificado autoassinado) e pede o env `backoffice` no ar (`pnpm nx dev backoffice`). No CI, sem Floci, o servidor standalone do build, o mesmo da imagem de produção, sobe no runner. O e2e não usa o BFF do Floci: o navegador simula o BFF, o `board` e o `process`, e cada pedido e cada resposta são conferidos contra o OpenAPI do serviço.

## Editor

O `.vscode/extensions.json` recomenda as extensões do repositório: `biomejs.biome` (formatação e lint), `dbaeumer.vscode-eslint` (as fronteiras do Nx), `ms-playwright.playwright`, `nrwl.angular-console` (Nx) e, para os serviços, `golang.go` (Go), `vscjava.vscode-java-pack`, `vscjava.vscode-gradle` e `redhat.vscode-quarkus` (Java). O `.editorconfig` define UTF-8, LF, 2 espaços e 80 colunas, com tabs em Go e `Makefile` e CRLF só em `*.bat`; o `.gitattributes` mantém o LF no checkout (inclusive do `gradlew`).

## Hooks do Git

O Lefthook (`lefthook.yml`) roda automaticamente:

| Hook         | O que faz                                                                                                                                                                                              |
| ------------ | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| `pre-commit` | Roda o Biome (`biome check --write --staged`) nos arquivos do commit e `gofmt -w` nos `*.go` do commit, e re-adiciona o que eles corrigiram. Java não entra: o Spotless leva 22 a 26 s com a JVM fria. |
| `commit-msg` | Valida a mensagem com o commitlint (Conventional Commits, em inglês).                                                                                                                                  |
| `pre-push`   | Roda `nx affected -t lint typecheck` contra `origin/main`, com 2 tarefas em paralelo. Os testes rodam no PR.                                                                                           |

Se um hook falhar, corrija a causa. Não use `--no-verify`.

## Fluxo de trabalho

1. Atualize a `main` e crie a branch: `git switch -c feat/customers-page`. O padrão é `tipo/descricao-curta` (`feat`, `fix`, `refactor`, `perf`, `docs`, `test`, `chore`).
2. Faça as mudanças em commits pequenos, no formato `tipo(scope): descrição`, **em inglês**, no imperativo e em minúsculas. Exemplo: `feat(backoffice): add customers page`.
   - O `scope` é o nome de um projeto Nx (`backoffice`, `backoffice-e2e`, `infra-local`) ou um de `workspace`, `ci`, `deps`, `release`, `docs`, `tooling`, `infra`.
3. Valide: `pnpm format:check`, `pnpm nx affected -t lint`, `-t typecheck` e os testes do que mudou. A suíte dos afetados, o build, o e2e e o Sonar rodam no PR, desde o rascunho. Se mexeu em Java, rode antes `./gradlew spotlessApply`: nenhum hook formata Java, e o `Checks` do PR reprova o que estiver fora do formato.
4. Abra o PR **para a `main`**, em rascunho: a esteira já roda nele. Com todos os checks verdes, marque como pronto.

## Problemas comuns

| Sintoma                                                               | Causa provável                                                          | O que fazer                                                                                                                                                     |
| --------------------------------------------------------------------- | ----------------------------------------------------------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Erro de sintaxe ou de módulo logo no `pnpm install` ou no `nx`        | Node diferente do 24.                                                   | Troque para o Node 24 (`fnm use 24`, `nvm use 24` ou equivalente).                                                                                              |
| `pnpm: command not found`, ou versão diferente da do `packageManager` | pnpm ausente ou desatualizado.                                          | Instale o pnpm 11; ele respeita o campo `packageManager`.                                                                                                       |
| `Port 3000 is already in use`, ou a 3000 do host ocupada              | O Floci publica a 3000 enquanto está no ar, ou outro processo a usa.    | Se for o Floci, o painel já está em `https://localhost:3000`; se for outro processo, pare-o. O e2e espera a 3000.                                               |
| Dev server responde 403 em `/_next/*`                                 | Você abriu o painel por um host que não está em `allowedDevOrigins`.    | Use `https://localhost:3000`, ou acrescente o host em `apps/frontend/backoffice/next.config.js` ([ADR 0006](../adr/0006-next-16-4-6-e-allowed-dev-origins.md)). |
| O navegador avisa de certificado inválido em `https://localhost:3000` | O listener usa o certificado autoassinado de `localhost` da plataforma. | Aceite a exceção, ou importe o certificado ([Rede e `FLOCI_HOSTNAME`](../../infra/local/README.md#rede-e-floci_hostname)).                                      |
| `https://localhost:3000` responde 403 e aponta outro endereço         | A borda (`infra-local-edge`) está no ar e só ela alcança o painel.      | Abra `https://backoffice.localhost:3000`, ou tire a borda com `pnpm nx run infra-local-edge:destroy`.                                                           |
| `apply` do `infra-local-backoffice`: "Contrato SSM incompleto"        | Falta a plataforma ou o deploy de uma API, que o env lê no SSM.         | Aplique o `infra-local-platform` e implante as APIs ([ordem](../guides/ordem-de-implantacao.md#ambiente-local-floci)), depois repita o `apply`.                 |
| A primeira tela do painel demora ou fica carregando                   | O `.next` está vazio: o `next dev` compila a tela na primeira visita.   | Espere (10 a 25 s) e acompanhe com `aws logs tail /ecs/backoffice-dev --follow`.                                                                                |
| Cache do Nx com resultado estranho                                    | Estado local antigo.                                                    | `pnpm nx reset`.                                                                                                                                                |
| `nx sync:check` falha                                                 | `tsconfig` fora de sincronia com as dependências.                       | `pnpm nx sync` e inclua o resultado no commit.                                                                                                                  |
| Hook `commit-msg` rejeita a mensagem                                  | Fora do padrão (idioma, tempo verbal, scope).                           | Leia o erro do commitlint; ajuste e recomite.                                                                                                                   |
| `playwright` pede o navegador                                         | Navegadores não instalados.                                             | `pnpm exec playwright install chromium`.                                                                                                                        |
| O e-mail da senha temporária ou do código não chega                   | O Floci não entrega e-mail.                                             | Leia-o em `http://localhost:4566/_aws/ses` (seção 3).                                                                                                           |

## Próximos passos

- [Criar uma página no backoffice](../guides/backoffice-nova-pagina.md)
- [Tarefas do Nx](../guides/nx-tarefas.md)
- [Visão de arquitetura](../architecture/overview.md)
