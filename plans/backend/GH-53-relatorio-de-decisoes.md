# GH-53: relatório de decisões

Relatório da issue transversal [#53](https://github.com/mateusmacedo/process-platform/issues/53), "Toda a infraestrutura no Floci, nada no host, nem em desenvolvimento", no formato do [relatório da entrega 01](./01-relatorio-de-decisoes.md). O plano é o [GH-53-infra-so-no-floci.md](./GH-53-infra-so-no-floci.md).

## Decididas pelo mantenedor

| Data e hora      | Questão                       | Escolha                                                                                                          |
| ---------------- | ----------------------------- | ---------------------------------------------------------------------------------------------------------------- |
| 20/12/2026 17:00 | Onde sobe a infraestrutura    | Toda no Floci; nada no host, nem em desenvolvimento, agora e nos desenvolvimentos futuros                        |
| 20/12/2026 20:49 | Quando atuar na #53           | Em seguida à #57                                                                                                 |
| 20/12/2026 21:00 | Como seguir com a #57 e a #53 | Seguir até as duas entrarem na `main`, pelos caminhos recomendados, registrando tudo pela rule `decision-report` |

- **Definição** (20/12/2026, antes das 17:00, quando a issue foi aberta): "toda a infraestrutura sobe no Floci, e nada sobe no host, nem em desenvolvimento. O pedido é garantir isso agora e nos desenvolvimentos futuros" (texto da issue #53, aberta às 17:00). A mensagem original não ficou na nota de continuidade; opções não registradas na fonte.
- **Plano para revisão** (20/12/2026, 17:01): o rascunho com os passos 0 a 8 e as decisões D1 a D5, com recomendação provisória, foi para a revisão do mantenedor, sem comentário até 20:49. Fonte: `plan-for-review.md` da sessão anterior, gravado às 17:01.
- **Atuar na #53** (20/12/2026, 20:49, mensagem do mantenedor, sem menu): "em seguinda atual sobre https://github.com/mateusmacedo/process-platform/issues/53". Opções não apresentadas. Leitura: começar a #53 depois da #57.
- **Seguir até a `main` pelos caminhos recomendados** (20/12/2026, 21:00, mensagem do mantenedor, sem menu): "seguir até finalizar a entrega ambas na main adotando os caminhos recomendados registrando tudo como manda a regra do projeto". Opções não apresentadas. Leitura: as decisões D1 a D5 do rascunho e as que surgirem passam a ser escolhas do assistente, registradas abaixo no momento de cada uma; o pedido autoriza o commit, o push, o PR e o merge da #53 na `main`. Não cobre force push, mudar limites do `heavy-run` nem apagar dados do ambiente (o `infra-local:reset` ou a remoção de volumes do Docker, que a política de exclusão manda confirmar).

## Escolhidas pelo assistente, pelo caminho recomendado

Cada entrada traz a questão, as opções com o que cada uma ganha e perde, a escolhida, o porquê e a fonte.

### Tipo e nome da branch (20/12/2026, 22:04)

- **Questão**: a issue tem a label `Improvement`, que o tooling liga ao prefixo `perf/`.
- **Opções**: 1) `feat/`, como na GH-39, também `Improvement` e de infraestrutura; ganha: o tipo diz o que a mudança é; perde: o prefixo não casa com a label. 2) `perf/`; perde: a mudança não é de desempenho. 3) `chore/`; perde: a mudança tem efeito no ambiente.
- **Escolhida**: 1, `feat/GH-53-infra-only-on-floci`, numa worktree nova a partir da `origin/main` com a #57 (`9dcdf5590`).
- **Fonte**: [relatório da GH-39](./GH-39-relatorio-de-decisoes.md), "Tipo e nome da branch".

### Critério do inventário (20/12/2026, 21:30, retorno de agente)

- **Questão**: o que conta como "sobe no host" no inventário (agente `Explore`, somente leitura, na `main` de `312d5bffd`).
- **Opções** (escolha do agente, registrada ao ler o retorno): 1) container que o próprio Floci cria pelo `docker.sock` (Lambda, RDS, tarefas do ECS, console) conta como Floci; o que o tooling do repositório sobe no host ou no Docker do host não conta; 2) todo container no Docker do host conta como fora. A opção 2 tiraria o próprio Floci do ar.
- **Escolhida**: 1. Pelo critério, sobem algo no host: `backoffice:dev`, `start` e `serve-static` (porta 3000), `watch-deps`, `backoffice-bff:serve` (4020), o `backoffice-bff:smoke` (o binário na 4021), o `integration:smoke` (receptor HTTP em Python na 18080), `quarkusDev`, `quarkusRun` e `quarkusRemoteDev` dos 12 projetos Java, o modo dev do `run-worker`, o `docker:run` dos dois workers, os geradores que criam `docker:run` e o `invoke-local` do plugin `nx-serverless`. Clientes que rodam e saem: o `temporal-cli.sh` (`docker run --rm`), o `flociTest`, os smokes, o Playwright e o Vitest.
- **Fonte**: retorno do agente, com arquivo e linha de cada item.

### Fatos que pesam no desenho (20/12/2026, 22:04)

- **BFF**: a Lambda do `backoffice-bff` não serve `/access/*` nem o canal de tempo real (SSE); os dois só existem no modo HTTP (`apps/backend/backoffice-bff/serverless.yml`, nota das rotas; `README.md`, "Canal de tempo real", "Onde roda"; [ADR 0045](../../docs/adr/0045-tempo-real-do-painel-por-sse-no-bff.md)). O painel falando só com a Lambda do API Gateway perderia a gestão de acesso e o tempo real.
- **Painel**: não tem imagem, repositório no ECR nem serviço no ECS; acha o BFF pelo rewrite de `/auth`, `/access` e `/panel-api` para o `BFF_URL` (`apps/frontend/backoffice/next.config.js`). A origem `http://localhost:3000` é o `backoffice/panel/base-url` do contrato, usado no callback e no logout do Cognito e no `PUBLIC_BASE_URL` do BFF.
- **Floci 2.6.0** (documentação crua da tag, `docs/services/ecs.md` e `elb.md`): a tarefa ECS monta pasta do host com `FLOCI_SERVICES_ECS_HOST_VOLUME_ROOTS` (lista de pastas liberadas); a porta de uma tarefa `awsvpc` só chega ao host com `FLOCI_SERVICES_ECS_PUBLISH_AWSVPC_PORTS_TO_HOST=true`, que vale para todas as tarefas, com uma tarefa por porta fixa; o listener do ALB abre dentro do container do Floci em qualquer porta, publicada no compose, e repassa WebSocket. A documentação não diz se o ALB repassa resposta em fluxo (SSE) sem buffer.

### Leitura do agente `architecture` (20/12/2026, 22:18, retorno de agente)

- **Pedido**: validar o desenho de partida (BFF em modo HTTP no ECS do Floci, sem ALB, com nome no Cloud Map; painel em `next dev` numa tarefa ECS com o repositório montado, atrás de um listener HTTP do ALB na 3000; dono do listener; ADR).
- **Retorno, com as fontes que ele citou**: (1) o BFF no ECS é Terraform em L4, mesmo binário, Lambda segue como destino (ADR 0004, 0008, 0009); o Cloud Map entra como opção desligada do `service-ecs`, no padrão do `temporal-server`; o env `services` cobraria os `*/api/base-url` antes das APIs existirem na ordem de implantação, então o BFF pede um env próprio de L4, aplicado depois dos deploys, como o `temporal`; o `parameter_host` troca o endereço em todas as variáveis, e o BFF precisa do endereço do navegador no `OIDC_ISSUER` e no logout e do da rede dos containers no resto; o SG dos serviços só aceita o ALB, e a ligação painel para BFF pede regra entre serviços em L1. (2) Listener HTTP com forward é o `terraform:S5332` que o ADR 0014 fechou; recomendação dele: HTTPS na 3000 com o certificado de `localhost` do L1, com a origem em `https://localhost:3000`; o painel em `next dev` não é artefato de L3 e fica como modo de desenvolvimento num ADR novo; o Fargate real provavelmente recusa volume do host ([NÃO VERIFICADO] pelo agente), então um módulo local à parte, e não opções no `service-ecs`; o `/` responde redirecionamento, falta o path de saúde. (3) Listener em L1 e regra em L4 pelo `service-route`, que hoje fixa listener e path. (4) ADR novo ("ambiente de desenvolvimento inteiro no Floci"), mudando os ADRs 0045, 0008, 0023, 0021, 0006, 0009, 0004 e, se o HTTP ficar, o 0014. Riscos: o `reuseExistingServer` do Playwright reutilizaria o painel do Floci; o SSE pelo ALB sem prova; o registro morto do Cloud Map; o `node_modules` do host com imagem glibc.

### Origem do painel e caminho do navegador até ele (20/12/2026, 22:33)

- **Questão**: como o navegador do host chega ao painel numa tarefa do ECS do Floci.
- **Opções**: 1) listener HTTPS do ALB na porta 3000, em L1, com o certificado de `localhost` que o `platform` já importa, e a porta publicada no compose; ganha: o caminho é o da AWS (ALB na frente da tarefa) e atende o ADR 0014; perde: a origem passa a `https://localhost:3000`, o que muda o `backoffice/panel/base-url`, o callback e o logout do Cognito e os cookies do BFF (`__Host-` e `Secure`), e pede aceitar o certificado autoassinado no navegador, no Playwright local e no MCP `next-devtools`; risco: o ALB do Floci guardar o SSE em buffer (sem prova); voltar atrás: tirar o listener e a porta e devolver o `base-url`. 2) `FLOCI_SERVICES_ECS_PUBLISH_AWSVPC_PORTS_TO_HOST=true`; ganha: a origem `http://localhost:3000` sem listener; perde: a flag vale para todas as tarefas, e o `run-worker` e o `activity-worker` publicam os dois a 8080 (`describe-task-definition`: `containerPort` 8080), então um deles não sobe, e todo serviço futuro precisa de porta própria no host; risco: o deploy 100/200 travar na porta presa; voltar atrás: desligar a flag. 3) listener HTTP com forward; perde: é o `terraform:S5332` que o ADR 0014 fechou, e a análise do Sonar o reprovaria.
- **Escolhida**: 1. A prova confere o login, o SSE por mais de 30 s, o hot reload e o certificado antes de qualquer Terraform.
- **Fonte**: retorno do agente `architecture`; ADR 0014; `docs/services/ecs.md` do Floci 2.6.0 ("Only one task at a time can reserve each stable port"); `aws ecs describe-task-definition` dos dois workers.

### Onde mora a tarefa do painel em desenvolvimento (20/12/2026, 22:33)

- **Questão**: o painel em `next dev` precisa do repositório montado do host.
- **Opções**: 1) módulo Terraform só do ambiente local, usado por um env de L4 próprio; ganha: os envs de nuvem não herdam opção que a AWS recusa; perde: um módulo a mais. 2) opções no `service-ecs`; perde: o Fargate não aceita volume do host, e a opção ficaria disponível onde não funciona.
- **Escolhida**: 1.
- **Fonte**: documentação do Amazon ECS, parâmetros da definição de tarefa ("For Amazon ECS tasks that are hosted on Amazon EC2 instances, you can use the optional `host` parameter and a `sourcePath`"); `infra/terraform/AGENTS.md`.

### BFF em container antes da borda (20/12/2026, 22:33)

- **Questão**: o ADR 0045 diz que a imagem, o ECR e o serviço ECS do BFF nascem junto com a borda (L5), e não antes; a #53 precisa do BFF em modo HTTP dentro do Floci já, porque a Lambda não serve `/access/*` nem o SSE.
- **Opções**: 1) antecipar a imagem e o serviço ECS do BFF, em L4, só no ambiente local, com ADR novo que revê o 0045; ganha: o painel inteiro funciona sem nada no host; perde: um runtime a mais do BFF para manter antes da borda; voltar atrás: apagar o env e a imagem, o painel volta a depender do BFF no host. 2) manter o 0045 e ficar com a Lambda; perde: a gestão de acesso e o tempo real do painel deixam de funcionar no ambiente local. 3) manter o BFF no host como exceção; perde: contraria a definição do mantenedor.
- **Escolhida**: 1.
- **Fonte**: ADR 0045; `apps/backend/backoffice-bff/serverless.yml` e `README.md`.

### Forma da entrega (20/12/2026, 22:33)

- **Questão**: a #53 junta infraestrutura nova, retirada de alvos e uma checagem mecânica que só passa depois da retirada.
- **Opções**: 1) três sub-issues da #53 (`--parent 53`), um PR cada, na ordem: (a) o BFF em container e o painel no Floci, com o ADR; (b) a retirada dos alvos e dos guias do host, com os smokes e o e2e local; (c) a rule `floci-only`, a checagem no `pnpm lint` e no CI e o hook; ganha: PRs menores, cada um com a esteira inteira e sem passar de 100 commits; perde: três rodadas de esteira. 2) um PR só; perde: um PR enorme, e a checagem não passa enquanto os alvos existem.
- **Escolhida**: 1, nas issues [#63](https://github.com/mateusmacedo/process-platform/issues/63), [#64](https://github.com/mateusmacedo/process-platform/issues/64) e [#65](https://github.com/mateusmacedo/process-platform/issues/65). Esta worktree fica com a #63, na branch `feat/GH-63-bff-and-panel-on-floci`; o plano e este relatório cobrem as três.
- **Fonte**: rule `github-tracking` (limite de 100 commits por PR); retorno do revisor.

### Correção: as partes sem issue mãe (20/12/2026, 22:34)

- **O que houve**: as três issues nasceram com `--parent 53`, como sub-issues da #53. A rule `github-tracking` diz que "o trabalho transversal fica só com a milestone, sem issue mãe".
- **Opções**: 1) tirar a relação de mãe (`removeSubIssue`) e ligar as partes pela dependência, a #64 bloqueada pela #63 e a #65 pela #64 (`addBlockedBy`), com a #53 citada no corpo de cada uma e fechada à mão, com comentário, quando a #65 entrar na `main`; ganha: segue a rule; perde: o GitHub não mostra o progresso da #53 pelas sub-issues. 2) manter as sub-issues; perde: contraria a rule.
- **Escolhida**: 1. Conferido: a #53 ficou com 0 sub-issues, e as dependências foram criadas.
- **Fonte**: rule `github-tracking`, seção "Labels, milestones e PRs".

### Como rodar a prova do passo 0 (20/12/2026, 22:36)

- **Questão**: a prova pede dezenas de chamadas ao Floci (recriar o container com a porta 3000 e o volume do host, imagem do BFF, duas tarefas, listener, login, SSE, hot reload).
- **Opções**: 1) delegar a um agente `general-purpose`, com o procedimento de reinício da GH-39, recursos próprios com o prefixo `probe-gh53-` apagados no fim, sem tocar no que o Terraform gerencia e com um só arquivo do repositório (o Dockerfile do BFF), enquanto o plano e o ADR andam em paralelo; ganha: o contexto da sessão principal fica para a implementação; perde: o detalhe chega pelo relatório do agente. 2) rodar à mão na sessão principal; perde: o contexto, numa entrega longa.
- **Escolhida**: 1. O override do compose (a porta 3000 e o `FLOCI_SERVICES_ECS_HOST_VOLUME_ROOTS`) fica no Floci depois da prova, porque a parte (a) o leva ao `docker-compose.yml`.
- **Fonte**: rule `agent-orchestration`; procedimento do [relatório da GH-39](./GH-39-relatorio-de-decisoes.md), "Reinício com a flag".

### Desenho do Terraform da #63, enquanto a prova roda (20/12/2026, 22:55 a 23:05)

Escolhas tomadas pelo caminho que a prova não muda (o listener HTTPS na 3000 já estava escolhido); se a prova reprovar o SSE pelo ALB, esta entrada é revista.

- **Listener a mais no ALB**: opções: 1) `additional_https_ports` genérico no módulo `alb`, com o certificado, a política e o 404 do principal; 2) um listener com o nome do painel no módulo. Escolhida: 1; ganha: o módulo segue sem saber de serviço; perde: nada. O `platform` publica `platform/alb/panel-listener-arn` e `-port`, e a porta entra no SG do ALB (`alb_listener_ports`).
- **Porta dos containers**: opções: 1) o BFF e o `next dev` na 8080 dentro do container, com o listener na 3000; 2) o `next dev` na 3000. Escolhida: 1; ganha: a porta fica na faixa que o SG dos serviços aceita do ALB (8080 a 32767, módulo `network`) e é a `PORT` padrão do `service-ecs`; perde: nada, a origem do navegador é a do listener.
- **Rede do BFF**: SG próprio no L1 (`platform/backoffice-bff-security-group/id`), que aceita só o SG dos serviços (onde roda o painel) na 8080, no molde do SG do Temporal. Alternativa: regra do SG dos serviços para ele mesmo; perde: abriria todo serviço para todo serviço.
- **Pastas do host liberadas no Floci**: opções: 1) `FLOCI_SERVICES_ECS_HOST_VOLUME_ROOTS` com a raiz do repositório, achada pelo `git rev-parse --git-common-dir` nos alvos `up` e `reset` do `infra-local`, o que cobre as worktrees em `.claude/worktrees`; 2) `FLOCI_SERVICES_ECS_ALLOW_UNSAFE_HOST_VOLUMES=true`; perde: libera qualquer pasta do host. Escolhida: 1; vazio, nenhuma pasta é montável.
- **Cloud Map no `service-ecs`**: opção desligada (`service_discovery_namespace = null`), no molde do `temporal-server`, com a saída `service_discovery_address`; teste novo no `service_ecs.tftest.hcl`.
- **Módulo do painel**: `dev-server-ecs`, só local: tarefa com o volume do host no mesmo caminho, o UID:GID do host, `HOME=/tmp`, a pasta do projeto, 3 GB, target group `ip` com matcher 200 a 399 e troca 0/100 (dois `next dev` gravariam o mesmo `.next`); a regra fica no `service-route` que já existe. Quatro testes no `dev_server_ecs.tftest.hcl`.
- **Env**: `envs/local/backoffice` (`infra-local-backoffice`, L4), depois dos deploys das APIs, como pediu o agente `architecture`. As variáveis do BFF são montadas aqui, uma a uma, com o endereço do navegador no emissor e no logout e o da rede dos containers no resto (`localhost:4566` para `floci:4566`), no molde do `serverless.yml` da Lambda; o `parameter_host` do env `services` fica como está. O BFF lê o segredo do app client por política na role da tarefa. O caminho do repositório e o UID:GID entram por `TF_VAR_` nos alvos `plan`, `apply` e `destroy`, porque mudam por máquina e por worktree.
- **Imagem do Node**: `node:24-bookworm-slim` (glibc, o `node_modules` do host tem o SWC do Next para glibc) fixada por digest, espelhada no repositório `process-platform-backoffice-dev` pelo `image.sh mirror-floci`, com o custom manager do Renovate estendido ao `images.auto.tfvars` do env novo.
- **Fonte**: `infra/terraform/modules/{alb,network,service-ecs,service-route,temporal-server}`; `apps/backend/backoffice-bff/serverless.yml`; `renovate.json`; `docs/services/ecs.md` do Floci 2.6.0. Validação: `terraform test` do `alb` (6), do `service-ecs` (5) e do `dev-server-ecs` (4), `terraform validate` do `platform` e do `backoffice` e `tflint` do `backoffice`, sem erro.

## Resultado da prova do passo 0 (20/12/2026, 22:36 a 23:17, agente `general-purpose`)

Relatório completo do agente em `/tmp/claude-1000/s/397584156428/scratchpad/probe-gh53/RELATORIO.md` (scratchpad da sessão); os números que pesam no desenho:

- **Recriação do Floci** com a porta 3000 e o `FLOCI_SERVICES_ECS_HOST_VOLUME_ROOTS` (override fora do repositório, `docker compose up -d --no-deps floci` no `infra/local` do checkout principal): 20 s, o Temporal e os dois workers de volta em 53 s; os containers das Lambdas somem e voltam sob demanda (5 a 9 s na primeira chamada de cada API).
- **Imagem do BFF**: `apps/backend/backoffice-bff/Dockerfile`, no molde do `activity-worker`, 16,6 MB; o BFF partiu sem erro na tarefa e respondeu `/health` 204.
- **Painel**: a definição Fargate com volume do host foi recusada ("Fargate compatible task definitions do not support host volume sourcePath"); com compatibilidade EC2, em `awsvpc`, a tarefa rodou sem instância registrada. `next dev` pronto em menos de 1 s; a primeira compilação fria levou 24 s, e as telas autenticadas de 1 a 12 s na primeira vez; pico de memória de 939 MiB.
- **Navegador**: `GET /` 307 para `https://localhost:3000/entrar`; o certificado da 3000 é o autoassinado de `localhost` do L1 (o mesmo da 8443, SAN só `DNS:localhost`).
- **Login**: o Cognito do Floci confere o `redirect_uri` (400 com um callback não registrado), e os seis serviços conferem o `client_id` do token contra o client do contrato (com um client próprio, `/auth/session` deu 502). Com o client do contrato e `PUBLIC_BASE_URL` em `https`: `/auth/session` 200, `/access/me` 200, cookies `__Host-bo_*` com `Secure`; o BFF recusa o `Origin` que não é o `PUBLIC_BASE_URL` (403).
- **SSE**: pelo ALB e pelo rewrite do Next, `ready` em 0,3 s e `: keepalive` a cada 15,0 s até 75 s, sem corte aos 30 s nem aos 60 s; repetido com o BFF pelo nome do Cloud Map.
- **Hot reload**: o WebSocket do Next 16 com Turbopack é `/_next/hmr` (101 pelo ALB, aberto 75 s); da escrita do arquivo no host ao `built` no WebSocket, 61 ms.

Decisões do agente, registradas ao ler o retorno (opções e motivos no relatório dele): recriar o Floci pelo procedimento da GH-39; reaproveitar as roles do `activity-worker` nas tarefas da prova (a prova não cobre IAM); client próprio no Cognito quando o `redirect_uri` foi recusado e, com o 502, um BFF de controle com o client do contrato; tarefa do painel em EC2; health check em `/_next/probe-health` com matcher 200 a 499, para a sonda não compilar telas; medir o hot reload pelo WebSocket, porque o Next 16 não registra recompilação no log; BFF e painel também como serviços ECS (Cloud Map e registro automático no ALB), além das tarefas avulsas.

### Ajustes do desenho pela prova (20/12/2026, 23:22)

- **Módulo do painel em EC2**: `requires_compatibilities = ["EC2"]` e `launch_type = "EC2"` no `dev-server-ecs`, com teste. Alternativa: copiar o código para a imagem; perde: o hot reload e o próprio pedido do volume do host.
- **Health check do painel**: `/_next/health` com matcher 200 a 499 (variável nova `health_check_matcher`), como na prova; ganha: a sonda não compila tela; perde: prova só que o servidor responde.
- **Um só client do Cognito**: o `backoffice_url` da plataforma passa a `https://localhost:3000`, que muda o callback e o logout do client do contrato e o `backoffice/panel/base-url`; o BFF no ECS lê o `PUBLIC_BASE_URL` dali. Alternativa: client próprio para o painel do Floci; perde: os serviços recusam o token pelo `client_id`.
- **Security groups**: o Floci não aplica SG (3000 e 4020 passaram sem regra na prova); as regras do desenho (3000 no SG do ALB, a 8080 do BFF só para o SG dos serviços) ficam para a AWS e para a leitura do código.
- **Fonte**: relatório da prova.

### State do Terraform na worktree (20/12/2026, 23:22)

- **Questão**: o env `platform` muda (listener, SG, contrato, repositórios do ECR, client do Cognito), e o state dele está no checkout principal (`infra/terraform/envs/local/platform/terraform.tfstate`, fora do git); a worktree não tem nenhum.
- **Opções**: 1) como na GH-39: copiar o state do `platform` para a worktree, com cópia de segurança em `/tmp/claude-backups/`, aplicar daqui e, depois do merge, devolver o state ao checkout principal; ganha: o ambiente no ar recebe a mudança sem o `reset`; perde: dois lugares com state até o merge. 2) aplicar do checkout principal; perde: ele está na `main`, sem o código novo. 3) `reset` e subida do zero; perde: apaga os dados do ambiente, o que pede a confirmação do mantenedor.
- **Escolhida**: 1. O env `backoffice` nasce com state novo, na worktree, e vai junto para o checkout principal depois do merge.
- **Fonte**: [relatório da GH-39](./GH-39-relatorio-de-decisoes.md), "State do Terraform na worktree".

### Primeiro apply do env `backoffice` (20/12/2026, 23:24 a 23:31)

- **Platform**: o plan da worktree, com o state copiado (cópia de segurança em `/tmp/claude-backups/20261220_232256/`), mostrou só o esperado: 18 recursos novos (o listener da 3000, o SG do BFF, os repositórios `process-platform-backoffice-bff` e `process-platform-backoffice-dev`, a regra da 3000 no SG do ALB e as chaves do contrato) e 2 alterados (o `backoffice/panel/base-url` e o callback do client `backoffice`), nada destruído; o apply e o smoke do `platform` passaram.
- **Correção no env**: o primeiro apply falhou no target group do painel com `InvalidClientTokenId`, porque o `providers.tf`, copiado do env `temporal`, não apontava o `elbv2` para o Floci, e o provider chamou o endpoint real da AWS com as credenciais fictícias. Opções: 1) acrescentar o `elbv2` aos endpoints; 2) copiar o `providers.tf` do env `services`; perde: endpoints de serviços que este env não usa (EKS, EC2, autoscaling). Escolhida: 1. O segundo apply criou o resto.
- **Smoke**: `infra-local-backoffice:smoke` com saída 0: `https://localhost:3000/entrar` respondeu 200 em 17 s (a primeira compilação), e `/auth/session` sem sessão respondeu 401 pelo BFF do Floci.
- **`next-env.d.ts`**: o `next dev` o reescreve ao partir (`./.next/types` vira `./.next/dev/types`), e com o painel sempre de pé a worktree montada fica suja. A documentação do Next 16 recomenda pô-lo no `.gitignore` e rodar `next typegen` antes do typecheck. Opções: 1) fazer isso na #64, que mexe no fluxo de desenvolvimento do painel; 2) aqui; perde: mexe no typecheck do painel e no CI fora do escopo da #63. Escolhida: 1; até lá, o arquivo é restaurado com `git checkout --` (o `next dev` só o reescreve ao partir).
- **Fonte**: saída do `plan`, do `apply` e do `smoke`; documentação do Next.js 16 ("We recommend adding `next-env.d.ts` to your `.gitignore` file").

### Conferência no navegador (20/12/2026, 23:33 a 23:37)

- **Como**: o Playwright do MCP compartilhado, num contexto próprio com `ignoreHTTPSErrors` (o servidor do MCP não aceita o certificado autoassinado por conta própria), e uma pessoa descartável no grupo `platform-admins` (`gh63-browser@example.test`), como o smoke do BFF faz. Alternativa: o Chrome de quem desenvolve; perde: mexeria no navegador do mantenedor.
- **Resultado**: `https://localhost:3000` abriu a tela de entrada; o login passou pelo Cognito do Floci e voltou ao painel com os cookies `__Host-bo_access`, `__Host-bo_id` e `__Host-bo_refresh` (`Secure`); `/auth/session` e `/access/me` responderam 200 (captura em `/tmp/claude-1000/s/397584156428/scratchpad/gh63-painel-logado.png`). A criação de um espaço de trabalho (`POST /access/workspaces`) respondeu 201 e a lista o trouxe; o `EventSource` do canal de tempo real recebeu `ready` em 1,5 s e seguia aberto aos 40 s, sem erro.

### O e2e local e a porta 3000 (20/12/2026, 23:38)

- **Questão**: com o Floci publicando a 3000, o `next dev` que o Playwright sobe localmente em `127.0.0.1:3000` não consegue a porta.
- **Opções**: 1) deixar a troca do e2e local para o painel do Floci na #64, como o plano diz; ganha: a #63 fica no que entrega; perde: até a #64, o e2e local só roda com outra porta ou com o painel do Floci; risco: nenhum PR no meio, porque a #64 vem em seguida. 2) trocar já na #63; perde: mistura as partes.
- **Escolhida**: 1. O `backoffice-e2e` não é afetado pela #63 (`nx show projects --affected`: o BFF, os projetos de infra e a raiz), então a esteira desta parte não roda o e2e.

### Documentação da #63 (20/12/2026, 23:39)

- **Questão**: a mudança toca guias, READMEs, `AGENTS.md` e sete ADRs com frases que ficaram falsas.
- **Opções**: 1) delegar a um agente `mmda-flow:docs` (Sonnet), com lista fechada de arquivos e os fatos provados, sem tocar no que é da #64; ganha: a validação do Terraform e do BFF anda em paralelo; perde: a revisão do texto dele fica comigo. 2) escrever aqui; perde: o tempo da validação.
- **Escolhida**: 1.

### Esteira local da #63 até aqui (20/12/2026, 23:39 a 23:40)

- `pnpm nx affected -t fmt`, `validate`, `lint`, `test`, `typecheck` e `build` (um alvo por chamada, pela trava e pelo `heavy-run`), `pnpm nx sync:check`, `bash tools/lint-actions.sh` (o `renovate.json` mudou) e `gofmt -l`: verdes. O `validate` do `infra-local` falhou na primeira vez, porque toda variável do compose precisa estar no `.env.example`; a `FLOCI_ECS_HOST_VOLUME_ROOTS` entrou lá, vazia e explicada.

### Revisão da documentação da #63 (20/12/2026, 23:49 a 23:50)

- **Retorno do agente de docs**: 14 arquivos (o guia de subida, a ordem de implantação, os READMEs e `AGENTS.md` do Floci, do Terraform, do BFF e do painel, e os ADRs 0004, 0008, 0009, 0023 e 0045); o 0006 e o 0021 ficaram como estavam, porque nenhuma frase deles ficou falsa. Decisões dele: tirar a estimativa de 15 minutos da subida, que não valia mais; corrigir a linha L3 da ordem de implantação ("nenhum serviço tem imagem OCI"), que já era falsa para os workers; registrar o MCP `next-devtools` como não conferido com o certificado autoassinado.
- **Frases falsas fora da lista dele**: as que a #63 tornou falsas foram corrigidas aqui: a contagem de módulos e envs do ADR 0011, as imagens OCI do `AGENTS.md` de `apps/backend` e as variáveis novas nos READMEs do `alb` e do `service-ecs`. Ficam para a #64, que retira o fluxo do host: o `nx dev` do `README.md` e do `docs/architecture/overview.md`, o `BFF_URL` do `docs/guides/backoffice-api.md`, o `next-devtools` da rule `nextjs-16` e o `webServer` do `AGENTS.md` do e2e. Ficam como estão, por já serem imprecisas antes da #63 e não ficarem falsas com ela: os envs "`platform` e `services`" no índice de escopos do `AGENTS.md` e no `README.md` da raiz, o exemplo do módulo `cognito` (`http://localhost:3000` é só o exemplo do README) e o padrão de portas do módulo `network` (443 e 80 seguem o padrão; a plataforma passa a 3000).
- **Validação**: `pnpm format:check` e `node tools/ai/check-instructions.mjs` verdes.

### Achados da análise local do Sonar do PR #66 (21/12/2026, 00:27 a 00:28)

- **Análise**: `analyze-branch.sh --pull-request 66` (delta desde `c1009d76b`, 42 arquivos indexados, testes do `backoffice-bff` e do `backoffice`, 878 s): gate `OK`, notas novas em A, duplicação nova de 0%, nenhum hotspot e 3 achados abertos.
- **`docker:S8431` (2, `apps/backend/backoffice-bff/Dockerfile`, linhas 7 e 32)**: opções: 1) a exceção do ADR 0015 e da rule `ci-quality`, a única que o mantenedor decidiu: marcar como aceito, com o comentário que cita o ADR, como os achados iguais do Dockerfile do `activity-worker` (`WONTFIX` com o mesmo texto); 2) tirar o tag ou o digest; perde: contraria a rule `security` (`tag@digest`) e o Renovate. Escolhida: 1.
- **`shell:S7679` (1, `smoke.sh`, linha 14)**: o parâmetro posicional virou variável local nomeada; corrigido na causa. `shellcheck` e o próprio smoke contra o Floci passaram de novo.
- **Fonte**: `search_sonar_issues_in_projects` do PR 66; ADR 0015, "Exceção documentada"; resolução do achado `AaJ075xswfRwtjkblSHX` do `activity-worker`.

### Falha de processo: o e2e local não rodou antes do `ready` (21/12/2026, 00:32)

- **O que houve**: o `backoffice-e2e` passou a ser afetado quando os docs da #63 mudaram o `README.md` e o `AGENTS.md` do painel (`nx show projects --affected`: `backoffice` e `backoffice-e2e`), depois da conferência das 23:38, que não os listava. O PR #66 foi marcado como pronto às 00:32 sem o item `E2E` da rule `local-ci-first`.
- **Opções**: 1) seguir com o E2E do CI como garantia (a mudança no painel é só de documentação, e o resultado do e2e não depende dela) e levar o passo de reconferir os afetados depois da última mudança, antes do `ready`, ao fechamento da #64; perde: um item da esteira local não rodou. 2) voltar o PR a rascunho e rodar o e2e local; perde: o e2e local não roda com o Floci no ar, porque a 3000 é do listener do painel, o que a #64 resolve; a alternativa seria trocar a porta do e2e aqui, fora do escopo.
- **Escolhida**: 1. A causa é de processo: a lista de afetados foi conferida antes da última leva de arquivos; a correção do passo entra com a #64, que muda o e2e local.

### Início da #64 (21/12/2026, 00:44)

- **Worktree**: a mesma da #53, numa branch nova a partir da `origin/main` (`ff73485fc`), `feat/GH-64-no-dev-server-on-host`; a branch local da #63 foi apagada (`2758c00ed`, os commits na `main` pelo `git cherry`). Alternativa: worktree nova; perde: o painel do Floci monta o caminho desta, e trocar o caminho pediria outro apply. O state do `platform` e do `backoffice` segue nesta worktree até o fim da #53 e volta ao checkout principal no fechamento (alternativa: devolver já; perde: a #64 aplica daqui de novo).

### Desenho da #64 (21/12/2026, 00:45)

- **Alvos inferidos**: o `@nx/next` 24.1.1 sempre infere `dev`, `start` e `serve-static`, e o `@nx/docker` sempre infere `docker:run` para projeto com Dockerfile (agora também o `backoffice-bff`); nenhum dos dois tem opção para desligar (`dist/src/plugins/plugin.js` de cada um: `options.devTargetName ??= 'dev'` e `normalizeTarget(options?.runTarget, 'docker:run')`). Opções: 1) redefinir o alvo inferido no projeto, para ele fazer o caminho do Floci; 2) deixar e só negar no hook; perde: o alvo segue subindo algo no host para quem o chama de outro jeito. Escolhida: 1.
  - `backoffice:dev` vira o apply e o smoke do `infra-local-backoffice` (o painel no Floci), na configuração `nx` do `package.json` do painel.
  - `docker:run` do `run-worker`, do `activity-worker` e do `backoffice-bff` vira o push no ECR do Floci e o apply do env que roda o container (`infra-local-services` para os workers, `infra-local-backoffice` para o BFF); o `image.sh run` e o `container-env.sh` dos workers saem, e o gerador de serviço de container gera o mesmo `docker:run`.
  - `start` e `serve-static` ficam: são do CI (o e2e no runner, rule `login-required`), e na máquina a 3000 é do Floci.
- **`quarkusDev`, `quarkusRun` e `quarkusRemoteDev`**: o `@nx/gradle` os infere das tarefas do plugin do Quarkus, sem opção de exclusão (`docs/guides/servico-serverless.md`: só `testTargetName`, `ciTestTargetName` e `targetNamePrefix` funcionam). Opções: 1) no `build.gradle` da raiz, as três tarefas recusam com a mensagem do caminho do Floci, num lugar só; 2) redefinir o alvo em cada um dos 12 `project.json`; perde: 36 redefinições. Escolhida: 1. O modo dev do `run-worker` sai do README.
- **`backoffice-bff:serve`**: sai, com o `serve-local.sh`; o `local-env.sh` fica para o smoke, sem a `PORT`.
- **`invoke-local`** do `nx-serverless`: sai do plugin (alvo, opção, tipo e testes) e dos guias.
- **Smoke do BFF**: hoje roda o binário no host (4021) e, com o `PUBLIC_BASE_URL` em `https`, quebra (os cookies `__Host-` e `Secure` não voltam por `http`). Opções: 1) o smoke fala com o BFF do Floci pela origem do painel (`https://localhost:3000`), o caminho do navegador, e com a Lambda pelo API Gateway, mandando o cookie pelo cabeçalho; 2) pelo IP da tarefa; perde: o endereço muda a cada troca e não é o caminho do navegador. Escolhida: 1.
- **E2E local**: opções: 1) localmente, o Playwright usa o painel do Floci (`https://localhost:3000`, `ignoreHTTPSErrors`), sem `webServer`; no CI, segue o `backoffice:start` no runner; ganha: nada sobe no host, e o e2e local exercita o painel que se usa; perde: o e2e local pede o Floci com o env `backoffice` no ar; 2) o `next dev` do e2e noutra porta do host; perde: contraria a definição. Escolhida: 1. Os simulados do BFF e dos serviços seguem no navegador (`page.route`), então o BFF do Floci não entra nos testes.
- **`next-env.d.ts`**: sai do git e entra no `.gitignore`, como a documentação do Next 16 recomenda; um alvo `typegen` (`next typegen`) roda antes do `typecheck` do painel, para o arquivo existir na máquina e no CI. Alternativa: manter versionado; perde: o `next dev` do Floci suja a worktree montada a cada partida.
- **Passo de processo** (falha do PR #66): a linha `E2E` da rule `local-ci-first` passa a dizer que os afetados são conferidos no último commit, antes do `ready`.
- **Receptor do `integration:smoke`** (HTTP em Python na 18080, que a Lambda do Floci alcança): fica, como parte do teste: servidor de teste aberto e fechado pelo próprio teste, só durante ele. O critério entra na rule da #65.
- **Fonte**: código dos plugins no `node_modules`; `build.gradle`; `apps/backend/backoffice-bff/scripts/smoke-local.sh`; `apps/frontend/backoffice-e2e/playwright.config.mts`; retorno do agente de inventário.

### Retorno do agente do `nx-serverless` (21/12/2026, 00:59, retorno de agente)

- **Feito**: o `invoke-local` saiu do plugin (opção, tipo, builder, `INVOKE_CONFIGURATIONS`, schema e regras do `validate`, testes e README); o gerador de serviço de container gera o `docker:run` do Floci (o push e o apply do `infra-local-services`), sem os `container-env.sh__tmpl__` (go e java, para a lixeira); os READMEs gerados (worker, `service-go` comum e `service-java` HTTP) e o guia `servico-serverless.md` apontam o deploy no Floci. Validação dele: 300 testes do `nx-serverless` com 100% de linhas e ramos, `lint`, `typecheck` e `biome check` verdes.
- **Decisões dele**: 1) o `validate` passa a exigir o stage em toda operação, porque as três que sobraram já exigiam; o teste do padrão do `params` passou a usar `remove`; 2) sai o teste "não exige o stage no invoke-local"; 3) os testes do `container-env.sh` viram asserções de que `scripts/` não é gerado e de que o `docker:run` tem a forma pedida; 4) saem o `LOCAL_DOCKER_NETWORK` e o `dockerNetwork`, sem outro uso; 5) sai o `docker stop` dos READMEs de worker; 6) os READMEs gerados de `service-go` comum e `service-java` HTTP também deixaram de mandar rodar no host; 7) o `quarkusDev` saiu das listas de alvos do guia; 8) a descrição do entrypoint (o Go sobe o `net/http` na `PORT` sem `AWS_LAMBDA_RUNTIME_API`) fica, porque descreve o código e não manda rodar no host.
- **Ficou de fora, de propósito**: as linhas `%dev.` dos `application.properties` gerados, que são comportamento do perfil de desenvolvimento do Quarkus; com o `quarkusDev` recusando no Gradle, ficam sem uso, e tirá-las é limpeza à parte (Escoteiro).

### Smoke do BFF no Floci e o push dos workers (21/12/2026, 00:57 a 01:04)

- **Smoke novo do BFF**: com a Lambda implantada de novo (`pnpm nx deploy backoffice-bff`, porque o `PUBLIC_BASE_URL` dela ainda era o `http` da implantação anterior), a primeira rodada deu 67 conferências certas e 2 falhas: `GET .../processes` pelo BFF do Floci respondeu 502 (`process_relay_failed` em 10007 ms, o prazo do repasse), a partida a frio da Lambda do `process` depois da recriação do Floci; as chamadas seguintes ao `process` responderam em 1,7 s. A segunda rodada passou inteira (69 conferências, 159 s). O `shellcheck` do script dá os mesmos avisos que a versão da `main`, nenhum novo.
- **Smoke do `run-worker`**: sem `HEALTH_URL`, acha o endereço da tarefa no ECS (o container auxiliar da rede da tarefa, como o README já mandava fazer à mão): health UP em `172.20.0.8` e o workflow de verificação concluído.
- **Push dos workers no apply do env `services`**: o env usa a tag da HEAD para os dois workers, e o `docker:run` de um só publicaria só a imagem dele. Opções: 1) o `apply` do `infra-local-services` depende do `docker:push-floci` dos dois workers, como o do env `backoffice` depende do BFF e do espelho; ganha: todo apply acha as imagens da tag; perde: o push do outro worker a cada apply (a imagem que já existe no repositório `IMMUTABLE` não é enviada de novo); 2) deixar como estava; perde: o `docker:run` de um worker derrubaria o outro com imagem inexistente. Escolhida: 1.

### Documentação da #64 (21/12/2026, 01:05 a 01:20)

- **Agente de docs** (`mmda-flow:docs`, Sonnet, lista fechada): 20 arquivos (o `README.md` da raiz, a visão de arquitetura, os guias de API, tarefas do Nx, imagens e ordem de implantação, a subida local, o README, o `AGENTS.md` e a rule `nextjs-16` do painel, o `AGENTS.md` do e2e, o `AGENTS.md`, a rule `services-java` e a skill `skill-go` do backend, os READMEs do BFF, do `run`, do `run-worker` e do `activity-worker`, o README do Floci e o ADR 0006); sem mudança, porque seguem verdadeiros, o README e o `AGENTS.md` do Terraform, os ADRs 0004, 0009, 0012 e 0045 e a skill `skill-react-best-practices`.
- **Frases falsas fora da lista dele, corrigidas aqui**: o `BFF_URL=http://127.0.0.1:4020` do `.env.example` do painel (fica comentado, porque o env `backoffice` põe o valor na tarefa); o "sem Floci" do e2e no guia de página nova; o `PORT=8080 java -jar` e o `curl localhost:8080` dos READMEs do `board`, do `task`, do `process` e do `integration` (o artefato de container roda no Floci); o `go run` da tabela da skill `skill-go-db-patterns`; a interface do Temporal "à parte" no README do Floci. Ficam como estão: o exemplo do README do módulo `cognito` (só exemplo) e o ADR 0008 e a referência de fitness functions, que descrevem a prova de 2026-11-14.

### Teste dos afetados encerrado e a #65 em paralelo (21/12/2026, 01:18 a 01:23)

- **Teste dos afetados**: a mudança no `build.gradle` da raiz torna afetados os 27 projetos Java, e o `pnpm nx affected -t test` terminou com 143 (SIGTERM) depois de 8 min 26 s, sem teste reprovado no log ("Tasks not run because ... their batch ended before reaching them"); o `heavy-run` não tem limite de tempo, e a falta de memória daria 137. Opções: 1) repetir só o `test`, com `--parallel=1`, para os projetos que passaram saírem do cache e a memória cair; 2) repetir igual; perde: a mesma disputa. Escolhida: 1.
- **A #65 em paralelo**: opções: 1) uma worktree própria (`.claude/worktrees/GH-65-floci-only-guard`, branch `feat/GH-65-floci-only-guard`) a partir da branch da #64 (`ac0006076`), com um agente `general-purpose` (Sonnet) na rule `floci-only`, na checagem `tools/ai/check-floci-only.mjs` com testes, no `pnpm lint`, no passo do `ci.yml` e no hook, enquanto a #64 passa pela esteira; a validação dele usa a mesma trava (`flock`) e o `heavy-run`; ganha: a #65 fica pronta quando a #64 entrar; perde: um rebase sobre a `main` depois do merge da #64 (os commits iguais saem sozinhos); 2) esperar o merge da #64; perde: uma hora de relógio. Escolhida: 1. Os arquivos dele (`.agents/rules/floci-only.md`, `tools/ai/**`, `package.json`, `.github/workflows/ci.yml`, `docs/guides/github.md`) não cruzam com os da #64.

### Esteira local da #64 (21/12/2026, 01:10 a 02:19)

- `pnpm nx affected -t lint` (14 projetos), `-t typecheck` (3), `-t build` (31) e `-t test` (39 projetos, na segunda rodada, com `--parallel=1`, 2425 s), um alvo por chamada, pela trava e pelo `heavy-run`; `pnpm format:check`, `pnpm nx sync:check`, `gofmt -l` e `node tools/ai/check-instructions.mjs`: verdes.
- **E2E inteiro contra o painel do Floci** (`pnpm nx e2e backoffice-e2e`, `https://localhost:3000`): 322 testes passaram em 16,6 min, sem servidor no host.

### Achado da análise local do Sonar do PR #67 (21/12/2026, 02:53 a 02:54)

- **Análise**: `analyze-branch.sh --pull-request 67` (delta desde `ff73485fc`, 53 arquivos; testes com cobertura de todos os projetos Java, por causa do `build.gradle`, e dos demais afetados; 1797 s): gate reprovado pela nota de segurança do código novo (B), com um achado: `shell:S5332` (protocolo em texto claro) no `smoke-local.sh` do `run-worker`, linha 46, a URL `http://<IP da tarefa>:8080/health` que o smoke montava; a regra isenta o loopback, e por isso a URL antiga (`127.0.0.1`) não aparecia. Cobertura nova de 100%, duplicação nova de 0%.
- **Opções**: 1) ler o health de dentro da tarefa, pelo loopback do container (`docker exec` com o `curl` da imagem em `127.0.0.1:8080`), como o health check do ECS já faz; ganha: corrige na causa, e o smoke deixa de depender de o host alcançar as redes do Docker; perde: depende do `curl` na imagem, que o health check do ECS já usa; 2) aceitar o achado; perde: a rule `ci-quality` proíbe, e a exceção do ADR 0015 vale só para a `docker:S8431`; 3) montar a URL sem o literal; perde: só cala a ferramenta. Escolhida: 1. O smoke passou de novo (health UP pela tarefa e o workflow de verificação), e o README do worker acompanha.

### Entrega da #64 (21/12/2026, 02:53 a 03:25)

- **PR #67**: push às 02:59, `ready` às 03:02 depois das execuções do push, os 12 checks verdes (`Análise` em 20m38s e `Checks` em 21m42s, com a suíte Java inteira; `E2E` em 7m23s no runner), merge por rebase às 03:25 (`376687ff3`); a issue #64 fechou, e a issue e o PR foram a `Done`. A worktree da #53 ficou solta na `main` (o painel do Floci monta o caminho dela), e a branch local `feat/GH-64-no-dev-server-on-host` foi apagada (`83cf07209`, os 10 commits na `origin/main` pelo `git cherry`).

### Retorno do agente da #65 (21/12/2026, 03:03, retorno de agente)

- **Feito**: a rule `.agents/rules/floci-only.md` (sem `paths:`), a checagem `tools/ai/check-floci-only.mjs` com 126 testes, o passo no `pnpm lint` e o passo "Nada sobe no host" no `ci.yml`, a regra `hostServer` no `bash-guard.mjs` com os testes dele, e uma linha em `.agents/README.md`, nas rules `local-ci-first`, `ci-quality` e `process-enforcement` e em `docs/guides/github.md`. Validação dele: 604 testes do `ai-instructions` (99,53% de linhas e 96,71% de ramos), `pnpm lint`, `pnpm format:check` e `bash tools/lint-actions.sh` verdes. Na `main` de antes da #64, a checagem achava 13 ocorrências, todas retiradas pela #64.
- **Decisões dele**: 1) o padrão mora num predicado exportado do hook (`hostServerIn`), usado pelo hook e pela checagem, em vez de duas listas de expressões, para não duplicar código e para ler palavras, e não texto (`grep "next dev"` passa); 2) cada tipo de arquivo é lido do seu jeito: linha de shell nos `.sh` e nos blocos de Markdown, literais de texto nos `.mjs` e `.ts`, e o JSON inteiro (alvo `serve` ou `invoke-local` e referência `x:serve`); 3) a cerca do Markdown é lida por função, e não por expressão regular, que tinha retrocesso quadrático; 4) a lista de arquivos é a do git com os não versionados que ele não ignora, para a rule e a checagem nova entrarem na rodada local, e a falha do git é erro, e nunca "ok"; 5) as skills geradas ficam fora por `.agents/skills/(?!skill-)`; 6) os `playwright.config.*` e os `*__tmpl__` dos geradores entram; 7) uma exceção só, no esboço de teste de contrato de container da referência de fitness functions (`docker run -d` que o `trap` remove, e que o `--rm` quebraria). Lacunas que ele relatou: os alvos inferidos `start` e `serve-static` passavam no hook e na checagem; `spawn('next', ['dev'])` e `docker compose up` fora do `infra/local` escapam.

### O `start` e o `serve-static` do painel na guarda (21/12/2026, 03:05)

- **Questão**: o agente deixou passar `pnpm nx start backoffice` e `serve-static`, que sobem o `next start` no host; na máquina, a 3000 é do Floci, e esses alvos são do CI.
- **Opções**: 1) uma verificação a mais (`nxStart`) no hook e na checagem, com a exceção do `playwright.config.mts`, que só chama o `backoffice:start` no CI, e a linha do `start` fora do bloco de comandos do README do painel, explicada em texto; ganha: fecha a lacuna; perde: uma exceção a mais; 2) deixar; perde: o agente ou um guia podem subir o painel no host. Escolhida: 1. Os testes do hook e da checagem passaram a recusar esses alvos (605 testes, 99,53% de linhas e 96,72% de ramos).

### Base da #65 (21/12/2026, 03:26)

- Rebase da worktree da #65 sobre a `main` com a #64 (`376687ff3`): os commits da #64 saíram sozinhos, e ficam os 4 da #65. Na base nova, `node tools/ai/check-floci-only.mjs` (306 arquivos) e `node tools/ai/check-instructions.mjs` (22 rules) passam.

### Esteira local da #65 (21/12/2026, 03:27 a 03:57)

- Afetados: `ai-instructions`, `backoffice` e `backoffice-e2e` (pelo README do painel) e a raiz. `pnpm format:check`, `pnpm nx sync:check`, `bash tools/lint-actions.sh` (o `ci.yml` mudou), `pnpm lint` (com a checagem nova: 306 arquivos sem achado), `pnpm nx affected -t typecheck` (sem tarefa), `-t test` (2 projetos), `-t build` (o painel) e o e2e inteiro contra o painel do Floci: verdes, um passo por vez, pela trava e pelo `heavy-run`.

### Achado da análise local do Sonar do PR #68 (21/12/2026, 04:11 a 04:14)

- **Análise**: `analyze-branch.sh --pull-request 68` (delta desde `376687ff3`, 7 arquivos; testes do `backoffice` e do `ai-instructions`; 930 s): gate `OK`, notas novas em A, cobertura nova de 98,6%, duplicação nova de 0%, nenhum hotspot, e um achado: `javascript:S4043` em `tools/ai/check-floci-only.mjs` (o `sort` que altera o array dentro do `return`).
- **Opções**: 1) `toSorted`, que devolve um array novo (Node 24); 2) o `sort` numa linha própria; perde: muda o array no lugar, sem ganho. Escolhida: 1, corrigida na causa; os 605 testes do `ai-instructions` passaram de novo, e a análise foi repetida inteira, porque o código testado mudou.

### Entrega da #65 e fechamento da #53 (21/12/2026, 04:19 a 04:32)

- **PR #68**: push às 04:19 (`3d3f6edbd`) e `ready` às 04:19:46, depois das execuções do push; os 12 checks verdes (`Checks` em 4m43s, com o passo "Nada sobe no host"; `E2E` em 5m58s; `Análise` em 10m32s); merge por rebase às 04:31 (`d0f0ff9e3`). A #65 fechou, e a issue e o PR foram a `Done`.
- **#53**: fechada à mão às 04:32, como decidido na divisão em três partes sem issue mãe, com um comentário do que cada parte entregou e do que foi conferido, e passada a `Done` no Project.
- **Status update do Project**: a rule `github-tracking` pede um a cada entrega fechada. Opções: 1) publicar; ganha: o Project mostra o fechamento; perde: a #53 é transversal e não fecha entrega do roadmap; 2) não publicar, como no fechamento da #39 e da #57; perde: nada que a rule peça para trabalho transversal. Escolhida: 2 (fonte: os relatórios da GH-39 e da GH-57, sem status update).

### State do Terraform e o painel no checkout principal (21/12/2026, 04:32 a 04:50)

- **Questão**: o state do `platform` e do `backoffice`, aplicados da worktree da #53 desde a #63, estava na worktree, e a tarefa do painel montava a pasta dela.
- **Opções**: 1) devolver o state ao checkout principal, com cópia de segurança do que havia lá (`/tmp/claude-backups/20261221_043221/`), e aplicar o env `backoffice` de novo a partir do checkout principal; ganha: a tarefa do painel passa a montar o checkout principal, e a worktree pode sair; perde: uma troca das tarefas do painel e do BFF; 2) deixar o state na worktree; perde: a worktree não poderia sair (rule `github-tracking`). Escolhida: 1.
- **Feito**: o apply (137 s) criou 2 recursos, alterou 2 e destruiu 2: as definições de tarefa do painel, pelo caminho montado, e do BFF, pela imagem `sha-d0f0ff9`. O smoke do env passou depois do apply e de novo depois da remoção das worktrees, e o serviço do painel ficou com uma tarefa só, montando o checkout principal. Serials conferidos: `platform` 123 nos dois lugares; `backoffice` 21 na worktree e 28 no checkout principal, depois do apply. Os envs `data`, `services` e `temporal` nunca foram aplicados da worktree.
- **Worktrees**: `.claude/worktrees/GH-53-infra-only-on-floci` e `.claude/worktrees/GH-65-floci-only-guard` foram para a lixeira (sem alteração local, e os commits na `origin/main` pelo `git cherry`), com `git worktree prune`. As branches locais foram apagadas: `feat/GH-64-no-dev-server-on-host` (`83cf07209`) e `feat/GH-65-floci-only-guard` (`3d3f6edbd`).

### A `main` depois do merge (21/12/2026, 04:31 a 04:51)

- O CI e o CodeQL de `d0f0ff9e3` passaram, e a análise do SonarQube da `main` terminou com sucesso. O `bash tools/sonar/check-quality-gate.sh main` mostra o gate `OK`, as quatro notas em A, cobertura de linhas de 98% e de ramos de 94% e duplicação de 1,2%.
- **Análise da `main` no merge da #63** (`ff73485fc`, 00:42): falhou na compilação Java com 429 do Maven Central (`Received status code 429`), uma falha transitória, sem relação com o código. Opções: 1) repetir a execução; perde: analisa um commit que a análise seguinte já cobre; 2) nada; ganha: a análise do merge da #64 (`376687ff3`) cobre o mesmo código e mais. Escolhida: 2. Ela passou.

### Achados fora do escopo (21/12/2026, 04:40 a 04:45)

- **`Issue rules`**: falha em todo PR desde pelo menos o da GH-39 (20/12/2026). O evento `milestoned` chega também para PR, e o `tools/ai/github/check-issue.mjs` procura a issue com o número do PR ("Could not resolve to an Issue with the number of 68"). O `WHY:` do workflow diz que ele não reprova o run, mas reprova. É anterior a esta entrega e fica fora do escopo: foi reportado ao mantenedor, sem correção.
- **`bash-guard.mjs`**: o tokenizador lê a crase como substituição de comando também dentro de heredoc com delimitador entre aspas, e um texto com o comando do servidor de desenvolvimento do Next entre crases foi negado. É um falso positivo: o texto foi gravado pelo editor, e o caso foi reportado ao mantenedor como melhoria do hook.

### Registro em issue própria (21/12/2026, 04:45)

- **Questão**: o registro do fechamento estava só em comentários da #53.
- **Opções**: 1) issue e PR de registro, como a #61 fez para a #57; ganha: o relatório do repositório guarda o fechamento (rule `decision-report`); perde: mais uma volta pela esteira; 2) só os comentários; perde: o relatório termina antes do fechamento. Escolhida: 1, a #69.

### Merge do registro (21/12/2026, 04:57 a 05:01)

- **PR #70** (#69): `ready` às 04:57, depois das execuções do push; os 12 checks verdes; merge por rebase às 05:01 (`f3626d825`). A #69 fechou, e a issue e o PR foram a `Done`. A worktree `.claude/worktrees/GH-69-issue-53-closing-record` foi para a lixeira, com `git worktree prune`, e a branch local foi apagada (`d2ebbee1e`). A falha do `Issue rules` em PR, registrada acima como achado, foi corrigida depois pela [#71](https://github.com/mateusmacedo/process-platform/issues/71) ([relatório da GH-71](./GH-71-relatorio-de-decisoes.md)).
