# GH-39: relatório de decisões

Relatório da issue transversal [#39](https://github.com/mateusmacedo/process-platform/issues/39), "Servidor do Temporal como recurso do Floci (ECS e RDS)", no formato do [relatório da entrega 01](./01-relatorio-de-decisoes.md). O plano é o [GH-39-temporal-no-floci.md](./GH-39-temporal-no-floci.md). Cada escolha entra aqui no momento em que o caminho é escolhido, com as opções, a escolhida, o porquê e a fonte (rule `decision-report`).

## Decididas pelo mantenedor

| Data e hora      | Questão                                                                           | Escolha (pela recomendação)                                                                                      |
| ---------------- | --------------------------------------------------------------------------------- | ---------------------------------------------------------------------------------------------------------------- |
| 20/12/2026 12:35 | Onde ficam o plano e o relatório de um trabalho transversal, sem entrega numerada | Arquivos próprios da issue em `plans/backend/`, com o nome pela issue (`GH-39-...`), citados no índice           |
| 20/12/2026 12:39 | Aprovação do plano e do passo 0                                                   | Aprovar e rodar: o plano e o passo 0 inteiro, com o reinício do Floci                                            |
| 20/12/2026 13:13 | Ligar `FLOCI_SERVICES_RDS_ENDPOINTS_IN_VPC` no reinício da prova                  | Testar a flag, por override fora do repositório, e recriar o Floci sem ela no fim                                |
| 20/12/2026 13:56 | D1: endereço estável do servidor do Temporal                                      | Cloud Map: `serviceRegistries` no serviço ECS do servidor e o nome `temporal.<namespace>:7233` no SSM            |
| 20/12/2026 13:56 | Como seguir depois da D1                                                          | Seguir até a entrega entrar na `main`, pelos caminhos recomendados, registrando tudo pela rule `decision-report` |

- **Local do plano e do relatório** (20/12/2026, 12:35, pelo menu): a rule `decision-report` cobre só entregas numeradas (`NN-relatorio-de-decisoes.md`), e todas as entregas do roadmap fecharam. Opções apresentadas: 1) arquivos próprios em `plans/backend/`, com o nome pela issue; ganha: o formato das entregas e um registro fácil de achar; perde: uma convenção de nome fora do `NN-`. 2) as decisões no relatório da entrega 08, onde a #39 nasceu (relatório da 08, linha 14), como a #33 no da 03; perde: é o problema que motivou a rule (registro num relatório de outra entrega, difícil de achar), e o plano fica sem lugar. 3) o plano no corpo da issue e o relatório em arquivo; perde: o plano fica fora do repositório. Escolhida: 1. A convenção vai para a rule `decision-report` como passo do plano.

- **Aprovação do plano e do passo 0** (20/12/2026, 12:39, pelo menu): escolhida "Aprovar e rodar", com o reinício do Floci. Opções não registradas na fonte: a pergunta foi feita na sessão anterior, e a nota de continuidade só guardou a escolha.
- **Flag do endpoint do RDS na VPC** (20/12/2026, 13:13, pelo menu), depois de provar o caminho do proxy, o Cloud Map e o servidor no ECS. Opções apresentadas: 1) testar a flag; ganha: a D3 com prova dos dois caminhos; perde: uma recriação a mais do Floci, com os workers reiniciando duas vezes; risco: um relay que a recriação sem a flag não remover fica até o Floci parar; voltar atrás: recriar pelo compose do repositório. 2) só o proxy; ganha: um reinício só; perde: o endpoint na VPC fica só com a documentação. Escolhida: 1.

- **D1, endereço estável do servidor** (20/12/2026, 13:56, pelo menu), com o resultado do passo 0. Opções apresentadas: 1) Cloud Map; ganha: provado na 0b, nativo do ECS e igual na AWS, nome fixo no SSM; perde: o host não resolve o nome (fica para a D5); risco: no Floci 2.6.0, tarefa que cai sozinha deixa o registro, e o DNS devolve endereços mortos até o reinício do Floci; voltar atrás: tirar o `serviceRegistries` e o namespace e trocar o valor no SSM. 2) NLB TCP na 7233; ganha: um endereço para tarefas e host, com a 7233 publicada no Floci; perde: não provado, um recurso e uma porta a mais; risco: o relay TCP do Floci com streams gRPC longos. 3) IP da tarefa no SSM; perde: o IP muda a cada tarefa e a cada reinício. O Service Connect ficou fora: o Floci 2.6.0 não roteia os nomes dele. Escolhida: 1.

- **Seguir até a `main` pelos caminhos recomendados** (20/12/2026, 13:56, mensagem do mantenedor, sem menu): "seguir até finalizar a entrega na main adotando os caminhos recomendados registrando tudo como manda a regra do projeto". Opções não apresentadas. Leitura: as decisões D2 a D11 passam a ser escolhas do assistente, registradas abaixo no momento de cada uma; o pedido autoriza o commit, o push, o PR e o merge da #39 na `main`. Não cobre force push, a remoção dos volumes Docker que sobraram das provas (ficam relatados) nem mudar limites do `heavy-run`.

## Escolhidas pelo assistente, pelo caminho recomendado

Cada entrada traz a questão, as opções com o que cada uma ganha e perde, a escolhida, o porquê e a fonte.

### Ordem da #39 entre as issues restantes (20/12/2026, 10:27)

- **Questão**: o mantenedor pediu para iniciar as issues restantes na ordem.
- **Opções**: 1) pelo número; 2) pela prioridade do Project (#33 `P1`, #39 `P2`, #38 sem prioridade).
- **Escolhida**: as duas dão a #33 e depois a #39; a #38 é a issue fixa do relatório de métricas, reescrita toda segunda-feira pelo workflow `engineering-metrics.yml`, e não trabalho a fazer.
- **Fonte**: `gh project item-list 6`; `docs/guides/github.md`, seção "Métricas de engenharia". A decisão da #33 está no [relatório da 03](./03-relatorio-de-decisoes.md).

### Levantamento antes do plano (20/12/2026, 10:30 a 10:44)

- **Questão**: como levantar o estado atual antes de propor o plano, sem gastar o contexto principal.
- **Opções**: 1) um agente de leitura (Explore, modelo Sonnet), em segundo plano, enquanto a #33 seguia; ganha: o levantamento de dezenas de arquivos e da documentação do Floci e do Temporal sem disputar com a #33; perde: o retorno precisa ser conferido. 2) ler tudo direto; perde: o contexto principal e o tempo da #33.
- **Escolhida**: 1. As afirmações que sustentam o plano foram conferidas depois, direto no repositório (entrada seguinte).
- **Fonte**: retorno do agente, lido às 10:44.

### Conferência do levantamento (20/12/2026, 12:30)

- **Conferido**: a API do `run` não fala com o Temporal, só o `run-worker` (`apps/backend/run/README.md:5`; ADR 0040, linha 16), ao contrário do que a issue diz; a postcondition do contrato SSM em `infra/terraform/envs/local/services/main.tf:41`; o módulo `service-ecs` com um único container (`modules/service-ecs/main.tf:115`); o guia de ordem de implantação manda publicar as imagens antes do L4 (`docs/guides/ordem-de-implantacao.md`, perto da linha 74); o `start-dev` com SQLite, namespace e `workspaceId` no compose (`infra/local/docker-compose.yml:46-57`).
- **Não conferido no repositório** (só na documentação do Floci 2.6.0 citada pelo agente): o RDS com container real de Postgres, o alcance pelas tarefas ECS com `FLOCI_SERVICES_RDS_ENDPOINTS_IN_VPC` e a persistência no reinício. Por isso o passo 0 do plano é uma prova.

### Tipo e nome da branch (20/12/2026, 12:36)

- **Questão**: a issue tem a label `Improvement`, e o tooling liga essa label ao prefixo `perf/` (`tools/ai/github/tracking.mjs`, `BRANCH_TYPE_LABELS`).
- **Opções**: 1) `feat/`, como as mudanças de infraestrutura do histórico (`feat(infra)` em 10 commits, `feat(infra-local)` em 3); ganha: o tipo diz o que a mudança é; perde: o prefixo não casa com a label. 2) `perf/`; perde: a mudança não é de desempenho. 3) `chore/`; perde: a mudança tem efeito no ambiente.
- **Escolhida**: 1, `feat/GH-39-temporal-server-on-floci`. O PR herda a label `Improvement` da issue (`pr-create.mjs`), e o labeler só põe tipo quando falta.
- **Fonte**: `git log --format=%s origin/main`; `tools/ai/github/pr-type-label.mjs`.

### Base da worktree (20/12/2026, 12:36)

- **Questão**: de onde nasce a worktree.
- **Escolhida**: da `origin/main` atualizada (`c2336944`, já com o PR #52 da #33), em `.claude/worktrees/GH-39-temporal-server-on-floci` (rules `worktrees` e `git`). Sem alternativa real: o trabalho anterior já estava na `main`.

### Forma do plano (20/12/2026, 12:40)

- **Questão**: como planejar uma mudança com 11 decisões abertas, das quais as de endereço, banco e bootstrap dependem de fatos que só a documentação do Floci afirma.
- **Opções**: 1) um passo 0 de prova no Floci (RDS alcançável e persistente, Cloud Map e o servidor completo com memória medida), com recursos descartáveis, antes das decisões D1 a D5 e D11, levadas ao mantenedor uma por vez com o resultado; ganha: cada decisão com evidência do ambiente real; perde: a prova reinicia o Floci, reimplantado hoje cedo. 2) levar as decisões agora, só com a documentação; perde: as recomendações ficam sem prova, e uma prova negativa depois desfaria o que foi decidido.
- **Escolhida**: 1, à espera da aprovação do plano. As decisões de menor raio (D6, D7, D8, D9 e D10) ficam com recomendação no plano, para registro aqui quando cada passo chegar.
- **Fonte**: [GH-39-temporal-no-floci.md](./GH-39-temporal-no-floci.md), seções "Passos" e "Decisões pendentes".

### Forma de rodar o passo 0 (20/12/2026, 12:50)

- **Questão**: como montar as provas 0a, 0b e 0c para que cada uma responda às decisões D1 a D5, com um só reinício do Floci.
- **Opções**: 1) o servidor da 0c como o serviço ECS da 0b (com `serviceRegistries`), o banco da 0a por trás dele e um único reinício no fim, cobrindo as três; ganha: a primeira prova de tarefa ECS contra o RDS e a volta do servidor depois do reinício, que nenhuma prova do repositório tem; perde: uma falha na 0c deixa a 0b sem o caso real, e pede um serviço leve de reserva. 2) cada prova separada, com o servidor da 0c num `docker run` solto; ganha: provas independentes; perde: não prova o ECS contra o RDS e pede um reinício por prova.
- **Escolhida**: 1. Recursos com o prefixo `probe-gh39-`, num cluster ECS próprio (`probe-gh39`), nas subnets e no security group que os workers já usam (`subnet-86bb3d92`, `subnet-99a75e63`, `sg-4b08759eb900e33ab`, só como referência, sem alterar). Linha de base de `docker ps -a`, volumes, redes e listagens do Floci antes de criar, e comparação no fim; o que sobrar é relatado, e não removido sem confirmação.
- **Fonte**: documentação do Floci 2.6.0 (`docs/services/ecs.md`, seções "Service discovery" e "Restarts"); `aws ecs describe-services --cluster process-platform-local`.

### Modo de reinício do Floci (20/12/2026, 12:50)

- **Questão**: o Floci no ar foi criado a partir do checkout principal (`com.docker.compose.project.working_dir` = `infra/local` da raiz), e a worktree não tem `.env`.
- **Opções**: 1) `docker restart process-platform-infra-local-floci-1`; ganha: mantém env, mounts e volume exatamente como estão; perde: nada para a prova. 2) `docker compose up` a partir da worktree; perde: recriaria o container com outro caminho de `./init/floci` e sem o `.env` do checkout. 3) `pnpm nx run infra-local:down` e `up`; perde: derruba e sobe o `temporal` do compose junto, fora do que a prova mede.
- **Escolhida**: 1.
- **Fonte**: `docker inspect process-platform-infra-local-floci-1` (labels do compose); `infra/local/project.json`, alvos `up`, `down` e `reset`.

### Versão do Postgres, shards e imagens da prova (20/12/2026, 12:50)

- **Questão**: com que Postgres, quantos shards e quais imagens rodar a 0c.
- **Opções do Postgres**: 1) 16, a imagem padrão do RDS do Floci (`postgres:16-alpine`, já baixada) e a do compose oficial do Temporal; 2) 17.4, a da prova de 02/12 (`00-fundacao.md`); perde: não é a do compose oficial do Temporal. **Escolhida**: 1.
- **Shards**: o padrão da imagem `temporalio/server` (`NUM_HISTORY_SHARDS`, 4), conferido no log; fixo na criação do banco, como o plano registra nos riscos. Opções não comparadas: o número só importa para a medida de memória, e a decisão fica com a D7.
- **Imagens**: `temporalio/server:1.32.4@sha256:2626fe0b...` e `temporalio/admin-tools:1.32.4@sha256:23566c90...` (digests do índice multi-arch, `docker buildx imagetools inspect`), puxadas do Docker Hub pela própria tarefa. O espelho no ECR do Floci (D9) não entra na prova, porque não muda o que ela mede.
- **Fonte**: documentação do Floci 2.6.0 (`docs/services/rds.md`, `FLOCI_SERVICES_RDS_DEFAULT_POSTGRES_IMAGE`); `temporalio/samples-server`, `compose/docker-compose-postgres.yml` e `compose/.env` (fixados em 1.33.0: env recusado pela 1.32.4 é dado da D7, e não falha da prova).

### Endpoint do RDS na VPC (`FLOCI_SERVICES_RDS_ENDPOINTS_IN_VPC`) (20/12/2026, 12:50)

- **Questão**: o compose não liga a flag nem publica as portas 7001 a 7099, então a 0a aprovada só prova o caminho do proxy (o host do Floci na porta do proxy). O endpoint na VPC, que é como o RDS da AWS responde, pede recriar o Floci com a flag.
- **Opções**: 1) provar agora tudo o que não pede reinício e, antes do reinício já aprovado, perguntar ao mantenedor se ele pode levar a flag por um override fora do repositório, revertido no fim; ganha: a D3 com evidência das duas opções; perde: uma pausa e um segundo reinício para reverter. 2) provar só o proxy; perde: a D3 fica com uma opção sem prova. 3) ligar a flag sem perguntar; perde: passa do texto aprovado da 0a.
- **Escolhida**: 1. Se for testar, a instância nasce com um DB subnet group nas subnets dos workers: sem o grupo ela cai na VPC default, e o teste dá falso negativo.
- **Fonte**: `infra/local/docker-compose.yml` (serviço `floci`); documentação do Floci 2.6.0 (`docs/services/rds.md`, seção "Endpoints in a VPC").

### Correção na prova: segredo com quebra de linha (20/12/2026, 12:59)

- **O que houve**: o servidor saiu com `pq: password authentication failed for user "temporal"`. O segredo da prova foi criado com `--secret-string file://...`, que leva a quebra de linha do arquivo; a senha do banco foi passada sem ela. Erro da montagem da prova, e não do Floci: o `secrets` com `valueFrom` do Secrets Manager entregou o valor à tarefa.
- **Correção**: `put-secret-value` com o valor sem a quebra e `--force-new-deployment`. Sem alternativa a comparar.
- **Fonte**: log da tarefa `probe-gh39-temporal` (12:59).

### Arquivo de dynamic config do servidor na prova (20/12/2026, 13:03)

- **Questão**: a `temporalio/server:1.32.4` parte com `unable to validate dynamic config: /etc/temporal/config/dynamicconfig/docker.yaml: no such file or directory`; a imagem não traz o arquivo, o compose oficial o monta por volume, e o módulo `service-ecs` não tem volume nem `command`.
- **Opções**: 1) na prova, `entryPoint` que grava o arquivo em `/tmp` e aponta `DYNAMIC_CONFIG_FILE_PATH` para ele, antes do `entrypoint.sh` da imagem; ganha: sobe sem imagem nova nem volume; perde: o módulo precisa aceitar `entryPoint` e `command` (ou o equivalente) para levar isso adiante. 2) imagem própria com o arquivo; perde: um build novo só para a prova, e é decisão da D9. 3) volume; perde: o Floci e o módulo não têm EFS nem bind para isso hoje.
- **Escolhida**: 1, primeiro com o arquivo vazio, para medir quanto o `workspaceId` leva para valer sem o `system.forceSearchAttributesCacheRefreshOnRead` do compose oficial. O resultado vai para a D4 e a D7.
- **Fonte**: log da tarefa `probe-gh39-temporal` (13:02); `temporalio/samples-server`, `compose/docker-compose-postgres.yml` (volume de `dynamicconfig`).

### Reinício com a flag: recriação em vez de `docker restart` (20/12/2026, 13:15)

- **Questão**: a decisão do mantenedor das 13:13 muda o modo de reinício escolhido às 12:50: a env de um container não muda com `docker restart`.
- **Opções**: 1) `docker compose up -d --no-deps floci` no diretório do projeto do compose no ar (`infra/local` do checkout principal, na `main` em `c2336944f`, com o `docker-compose.yml` igual ao versionado), com um override no scratchpad que só acrescenta a flag, e no fim o mesmo comando sem o override; ganha: o mesmo projeto, volume e rede, e só o `floci` recriado; perde: nada para a prova. 2) `docker run` de um Floci à parte; perde: outro estado e outra rede, fora do que a prova mede.
- **Escolhida**: 1. Antes, um DB subnet group `probe-gh39-subnets` com as subnets dos workers. Depois da recriação com a flag: conferir o dado, a porta e o endpoint da instância, o Cloud Map, o servidor e os workers; mover a instância para o grupo (`ModifyDBInstance`) e apontar o servidor para o nome do RDS na 5432. Depois da recriação sem a flag: conferir de novo e rodar os smokes.
- **Fonte**: `docker inspect process-platform-infra-local-floci-1` (labels do compose); documentação do Floci 2.6.0 (`docs/services/rds.md`, "Endpoints in a VPC": a instância sem DB subnet group fica na VPC default).

### Servidor de volta ao proxy antes de desligar a flag (20/12/2026, 13:17)

- **Questão**: sem a flag, o nome do RDS deixa de servir a 5432, e a tarefa do servidor apontada para ele (revisão 3) cairia no reinício.
- **Opções**: 1) voltar o serviço à revisão 2 (`floci:7001`) antes de recriar o Floci sem a flag; ganha: o reinício sem a flag mede o caminho que o compose do repositório oferece, com o servidor de pé; perde: nada. 2) recriar primeiro e trocar depois; perde: um laço de falha do servidor, que já deixou registros mortos no Cloud Map (ver os resultados).
- **Escolhida**: 1.
- **Fonte**: documentação do Floci 2.6.0 (`docs/services/rds.md`, "Endpoints in a VPC"); resultado da prova das 13:16.

### Smoke do `run-worker` com o endereço da tarefa (20/12/2026, 13:36)

- **Questão**: o `run-worker:smoke` falhou só no health (`esperado UP, veio sem resposta`): o padrão é `127.0.0.1:8080`, e o worker roda como tarefa ECS, sem porta no host. O workflow de verificação passou.
- **Opções**: 1) rodar de novo com `HEALTH_URL` no endereço da tarefa na rede `process-platform-floci`, como o README do worker prevê (linha 84); ganha: confere o health de verdade; perde: nada. 2) aceitar a falha do health como esperada; perde: o smoke fica vermelho sem conferência.
- **Escolhida**: 1. Passou (`HEALTH_URL=http://172.20.0.7:8080/health`).
- **Fonte**: `apps/backend/run/worker/scripts/smoke-local.sh`, linhas 8 e 27; `apps/backend/run/worker/README.md`, linha 84.

## Resultado do passo 0 (20/12/2026, 12:51 a 13:40)

Provas no Floci 2.6.0, com recursos `probe-gh39-*` criados pela API e removidos no fim. As medidas de memória são uma amostra (`docker stats`), e não um perfil.

### 0a. RDS Postgres

- `CreateDBInstance` (Postgres 16.4, imagem `postgres:16.4-alpine`) disponível em 32 s.
- **Sem a flag (caminho do proxy)**: o endpoint devolvido é `172.20.0.3:7001`, o IP do Floci na rede `process-platform-floci` (detectado sozinho, com `FLOCI_HOSTNAME` vazio), e não `localhost`. Containers e tarefas ECS conectam por esse IP e pelo nome `floci`; `localhost` recusa; o host conecta pelo IP (Linux). O servidor do Temporal no ECS usou `floci:7001`.
- **Com `FLOCI_SERVICES_RDS_ENDPOINTS_IN_VPC=true`**: o endpoint vira `probe-gh39-pg.<id>.us-east-1.rds.amazonaws.com:5432`, resolvido pelo DNS do Floci. Sem DB subnet group, a instância fica na VPC default (`172.31.0.10`), que as tarefas não alcançam; num grupo com as subnets dos workers, o nome aponta para `10.20.0.10`, a tarefa ECS abre a 5432 e o servidor do Temporal sobe por ele. Um container comum na `process-platform-floci` resolve o nome (com `--dns` do Floci), mas não alcança o endereço; o host alcança. O proxy continua escutando.
- **Persistência**: a linha gravada antes sobreviveu às duas recriações do Floci (com e sem a flag), com a mesma porta do proxy. Sem a flag, o relay da VPC some e o endpoint volta ao proxy.
- **Senha**: o `secrets` com `valueFrom` do Secrets Manager chega à tarefa. O Floci não aplica IAM (`infra/local/README.md`, linha 120), então a policy da role de execução não foi provada.

### 0b. Cloud Map

- Namespace privado na `vpc-6a14fc16` e serviço com `serviceRegistries`: o nome `temporal.<namespace>` resolve de outra tarefa ECS (as tarefas usam o DNS do Floci) e o `temporal operator cluster health` responde `SERVING` por ele. O endereço registrado é o da rede `process-platform-floci`.
- Um container comum na `process-platform-floci` só resolve com `--dns` do Floci; o host não resolve, mas alcança o IP da tarefa na 7233.
- `stop-task`: tarefa nova em 6 s, registro antigo removido, o nome segue resolvendo, e uma execução aberta continua `RUNNING`.
- **Defeito do Floci 2.6.0**: as tarefas que saem sozinhas (`EssentialContainerExited`, no laço de falha da partida) deixam o registro no Cloud Map. Em 9 minutos de laço ficaram cerca de 111 registros mortos, e o DNS (`MULTIVALUE`, até 8 respostas) devolvia 4 endereços mortos junto com o vivo. O reinício do Floci limpou todos.
- Depois de cada recriação do Floci, as tarefas voltaram em cerca de 25 s, com o banco de pé antes delas; o servidor subiu sem reinício e a execução aberta continuou.

### 0c. Servidor do Temporal

- `temporalio/server:1.32.4` como tarefa FARGATE (1024 CPU, 2048 MiB): sobe em cerca de 1 s depois do container, com 4 shards (`cluster describe`; o `start-dev` de hoje tem 1, na 1.32.2).
- A imagem exige um arquivo de dynamic config (`/etc/temporal/config/dynamicconfig/docker.yaml`) que não traz: sem ele, o servidor sai. Na prova, um `entryPoint` gravou um arquivo vazio em `/tmp`; o módulo `service-ecs` não tem `entryPoint`, `command` nem volume.
- Job de schema (`admin-tools` 1.32.4, script oficial `setup-postgres.sh`): 10 s na primeira vez, 1 s na segunda, as duas com saída 0. O `create` do banco existente só gera erro no log do Postgres.
- Namespace: `operator namespace create` falha com "already exists" na segunda vez (o script precisa do describe antes, como o oficial); `search-attribute create` repete sem erro. O `workspaceId` valeu cerca de 1 s depois, sem o `system.forceSearchAttributesCacheRefreshOnRead`.
- Memória: ocioso, servidor 76 MiB e Postgres 127 MiB; com 300 execuções iniciadas, sinalizadas e terminadas (10 em paralelo), servidor até 104 MiB e Postgres até 147 MiB; relay da VPC 6 MiB. O `start-dev` de hoje estava em 317 MiB, depois de 3 dias.

### Ambiente depois da prova

- Smokes, depois da segunda recriação: `run:smoke`, `run-worker:smoke` (com `HEALTH_URL`), `run-worker:smoke:activities` e `run:smoke:journey` passaram.
- Removidos: serviços, cluster e task definitions do ECS, serviços e namespace do Cloud Map, instância e subnet group do RDS, segredo e role.
- **Sobraram**, para decisão do mantenedor: o volume Docker da instância (o do RDS que termina em `49A31540ED7147B38C222215-1a713b`; o `DeleteDBInstance` não o apagou, como o de 02/12), a rede Docker da VPC default (criada pelo relay com a flag ligada), o log group `/aws/rds/instance/probe-gh39-pg/error` e as imagens `temporalio/server` e `temporalio/admin-tools` 1.32.4.
- O console do Floci sobe de novo na primeira visita (`infra/local/README.md`, linha 47).

### D2: quem publica `temporal/*` e em qual env (20/12/2026, 14:04)

- **Questão**: o ADR 0029 põe o servidor no L4 publicando o endereço no SSM, e o `plan` do env `services` exige, já na leitura, todo parâmetro que os workers usam (postcondition em `envs/local/services/main.tf`). O servidor no mesmo env dos workers quebraria a partida do zero.
- **Opções**: 1) um env próprio do servidor, `envs/local/temporal` (projeto Nx `infra-local-temporal`, L4), aplicado entre o `data` e o `services` no `local:provision`, que cria o serviço do Cloud Map, o serviço ECS e publica `temporal/frontend/address` e `temporal/namespace/name`; o namespace do Cloud Map fica no `platform` (L1, fundação de rede) e vai ao SSM; ganha: segue o ADR 0029 e o gate entre fases do ADR 0009, com um dono por recurso; perde: um env e um projeto Nx a mais, e o ADR 0009 ganha uma fase dentro do L4. 2) o servidor no `services`, com o endereço publicado pelo `platform` (o nome do Cloud Map é fixo); perde: o L1 publica parâmetro do domínio `temporal` e o endereço de algo que ainda não existe, contra o ADR 0029, e o `services` ganha um serviço fora do mapa `var.services` (imagem de terceiro, sem build). 3) manter o `03-temporal.sh` publicando a constante; perde: dois donos do contrato, contra o escopo do plano.
- **Escolhida**: 1.
- **Fonte**: ADR 0029, linha 35; ADR 0009 (camadas e "Gate entre fases"); `infra/terraform/envs/local/services/main.tf` (postcondition do contrato); `envs/local/platform/main.tf` (o L1 já publica a fundação de rede e o cluster ECS).

### D3a: alcance do RDS pelas tarefas (20/12/2026, 14:04)

- **Opções**: 1) endpoint na VPC: `FLOCI_SERVICES_RDS_ENDPOINTS_IN_VPC=true` fixo no compose, DB subnet group nas subnets da plataforma e security group do banco aceitando a 5432 do security group dos serviços; ganha: o `address` e o `port` do recurso vão direto ao SSM, como na AWS, sem contorno; perde: só tarefa na VPC (ECS) e o host (Linux) alcançam o banco, e não um container comum na `process-platform-floci`. 2) o proxy: o endpoint é o IP do Floci na `process-platform-floci` (muda quando o container é recriado) numa porta de 7001 a 7099; perde: pede um `WORKAROUND` para trocar o host por `floci`, e diverge da AWS.
- **Escolhida**: 1. Consequência para a D4: o que fala com o banco roda como container de tarefa ECS.
- **Fonte**: resultado da 0a, com e sem a flag (seção "Resultado do passo 0").

### D3b: senha do banco (20/12/2026, 14:04)

- **Opções**: 1) `random_password` no env `data`, gravada num segredo do Secrets Manager e entregue à tarefa por `secrets` com `valueFrom` no ARN do segredo; ganha: o caminho provado na 0c; perde: a senha fica no state local do Terraform (fora do git). 2) `manage_master_user_password` (o RDS cria o segredo); ganha: a senha fora do state; perde: o segredo é JSON, e o `valueFrom` com chave JSON (`:password::`) não foi provado no Floci.
- **Escolhida**: 1. A opção 2 fica como evolução para a conta AWS (roadmap).
- **Fonte**: resultado da 0c; documentação do Floci 2.6.0 (`docs/services/ecs.md` não descreve `secrets`; `docs/services/rds.md` cita o segredo gerenciado).

### D4: schema, namespace e `workspaceId` (20/12/2026, 14:04)

- **Opções**: 1) containers na própria tarefa do servidor: `schema` (`admin-tools`, não essencial, roda o setup idempotente), o servidor com `dependsOn` `SUCCESS` nele, e `namespace` (`admin-tools`, não essencial, com `dependsOn` `HEALTHY` no servidor, que descreve antes de criar o namespace e cria o `workspaceId`); ganha: "criados com o servidor, pelo Terraform", como o ADR 0029 pede, a cada partida (inclusive no reinício do Floci), sem servidor em laço por falta de schema (o laço deixa registros mortos no Cloud Map); perde: uma tarefa com três containers e um módulo próprio, e a espera de até 60 s do `startTimeout` do Floci. 2) uma tarefa avulsa (`RunTask`) no `local:provision`; perde: a ordem fica num script, e o reinício do Floci não refaz nada. 3) `terraform_data` com `local-exec`; perde: provisioner, fora do modelo declarativo.
- **Escolhida**: 1, num módulo novo `modules/temporal-server` usado pelo env `temporal` (o `service-ecs` segue com um container para os dois workers).
- **Fonte**: documentação do Floci 2.6.0 (`docs/services/ecs.md`: `dependsOn` com `COMPLETE`, `SUCCESS` e `HEALTHY`, `startTimeout` de 60 s); resultado da 0c (schema idempotente; namespace sem describe falha na segunda vez); a imagem do servidor tem `nc` para o health check.

### D5: acesso do host (20/12/2026, 14:04)

- **Opções**: 1) um script `infra/local/scripts/temporal-address.sh` que lê no Cloud Map (`list-instances`) o IP da tarefa e devolve `ip:7233`; os scripts que usam a CLI rodam o `admin-tools` num `docker run` na `process-platform-floci` com esse endereço, e o `flociTest` e o `%dev` leem `TEMPORAL_ADDRESS`; ganha: um mecanismo só, provado (host e container chegam no IP da tarefa na 7233); perde: depende do host Linux, que roteia para as redes do Docker. 2) um encaminhador (`socat`) no compose publicando a 7233 no loopback; perde: contraria o critério "nada do Temporal no docker-compose". 3) NLB; já descartado na D1.
- **Escolhida**: 1. O `discover-instances` não serve: o CLI chama o host com o prefixo `data-`.
- **Fonte**: resultado da 0b; os usos em `apps/backend/run/worker/scripts/{smoke-local,promote-version}.sh`, `apps/backend/access/scripts/smoke-workspace-deletion.sh`, `FlociProfile.java:38`, `application.properties:36` e `infra/local/project.json:63`.

### D6 a D11 e o número de shards (20/12/2026, 14:04)

- **D6, Web UI (8233)**: opções: retirar e documentar, ou rodar `temporalio/ui` no ECS. Escolhida: retirar; nenhum script nem guia a usa (só `infra/local/README.md:95` a cita).
- **D7, versão e dynamic config**: opções: 1.32.4 (o minor de hoje, 1.32.2) ou 1.33.0 (minor novo de 17/12). Escolhida: 1.32.4, para não trocar o motor e o minor juntos. O dynamic config repete o que o `start-dev` liga hoje (`system.forceSearchAttributesCacheRefreshOnRead`, `system.forceNexusEndpointRefreshOnRead`, o `persistenceMaxQPS` do frontend e do history, `history.hostLevelCacheMaxSize` e `frontend.namespaceRPS.visibility`), para os workers e os smokes verem o mesmo servidor; ganha: paridade com o que os smokes já validam; perde: valores de desenvolvimento no servidor local. Fonte: `temporalio/cli` v1.10.1, `internal/temporalcli/commands.server.go` e `internal/devserver/server.go`.
- **Shards**: opções: 1 (o `start-dev` de hoje), 4 (padrão da imagem e do compose oficial) ou 512 (o que a documentação do Temporal sugere para produção). Escolhida: 4, fixo por variável; vale para o banco local, e o número da conta AWS fica para quando ela existir. Fixo na criação do banco.
- **D8, ordem**: platform (Cloud Map), data (RDS e segredo), imagens publicadas antes, temporal (schema, servidor, namespace, com espera do serviço estável) e services (workers), no `local:provision`.
- **D9, imagens**: espelhadas em repositórios `process-platform-temporal-server` e `process-platform-temporal-admin-tools` do ECR do Floci, a partir de `tag@digest` fixado num lugar que o Renovate acompanha (custom manager). Opção descartada: puxar do Docker Hub na tarefa (provado, mas fora do L3 do ADR 0009).
- **D10, troca do servidor**: `maximumPercent` 100 e `minimumHealthyPercent` 0: nunca dois servidores contra o mesmo banco.
- **D11, "sobe tudo do zero"**: pelo guia de ordem de implantação, com as imagens publicadas antes e fora do `local:provision`, como as dos workers hoje.

### State do Terraform na worktree (20/12/2026, por volta das 14:07)

- **Questão**: os envs usam backend local, e o state do ambiente no ar está no checkout principal (`infra/terraform/envs/local/*/terraform.tfstate`, fora do git); a worktree não tem nenhum.
- **Opções**: 1) copiar o state do checkout principal para a worktree, aplicar a partir dela até o passo 10 (que recomeça do zero com o `reset`) e, depois do merge, copiar o state da worktree de volta ao checkout principal, com cópia de segurança antes; ganha: o marco A sem reimplantar as Lambdas, e o checkout principal fica em dia sem outro `reset`; perde: duas cópias do state ao mesmo tempo, e o checkout principal desatualizado até o fim. 2) `reset` já no começo, com o state novo na worktree, e um segundo `reset` com tudo reimplantado do checkout principal depois do merge; perde: duas reimplantações completas.
- **Escolhida**: 1. Nenhum `apply` roda a partir do checkout principal enquanto a #39 estiver aberta.
- **Fonte**: `infra/terraform/envs/local/*/versions.tf` (`backend "local"`); `ls` dos `terraform.tfstate` no checkout principal.

### Banco do Temporal no L2: módulo e proteção (20/12/2026, por volta das 14:10)

- **Questão**: como declarar a instância no env `data` e como protegê-la. O ADR 0029 fala em `prevent_destroy`; o repositório protege os dados do L2 pela proteção da própria API, ligada por padrão nos módulos e desligada no ambiente local, para o `local:destroy` levar tudo junto (`modules/dynamodb-table/main.tf`, `modules/s3-bucket`, `modules/cognito`).
- **Opções**: 1) módulo novo `modules/rds-postgres` (subnet group, security group, `random_password`, segredo e instância), com testes e README como os outros módulos do L2, e a proteção pela API (`deletion_protection`, com `skip_final_snapshot` e a janela de recuperação do segredo), ligada por padrão e desligada no env local; ganha: o padrão dos outros dados do L2 e o `local:destroy` funcionando; perde: um módulo a mais. 2) recursos soltos no env `data` com `prevent_destroy`; perde: o `prevent_destroy` não desliga por variável, e o `local:destroy` passaria a falhar no banco.
- **Escolhida**: 1. O ADR 0029 passa a dizer "protegido contra exclusão" no lugar de `prevent_destroy`, como as tabelas. O env `data` lê a VPC, as subnets e o security group dos serviços do SSM da plataforma (L1), a dependência para baixo do ADR 0009.
- **Fonte**: `infra/terraform/modules/dynamodb-table/main.tf` (NOTE da proteção); `modules/s3-bucket/README.md`; ADR 0029, linha 34.

### Containers da tarefa do servidor: `localhost` compartilhado (20/12/2026, por volta das 14:16)

- **Questão**: na D4, o container `namespace` fala com o servidor da mesma tarefa. No Fargate, os containers de uma tarefa `awsvpc` dividem a rede e se alcançam por `localhost`; no Floci 2.6.0, cada container tem a sua por padrão, e o `127.0.0.1` do vizinho é recusado.
- **Opções**: 1) `FLOCI_SERVICES_ECS_SHARED_TASK_NETWORK=true` no compose, que põe os containers da tarefa numa rede só, por um container auxiliar, como o pause container do ECS; ganha: o comportamento do Fargate, e o `namespace` usa `127.0.0.1:7233`; perde: vale para todas as tarefas do Floci (os workers passam a ter o auxiliar, e o Cloud Map registra o endereço dele), não provado na prova. 2) o `namespace` chama o servidor pelo nome do Cloud Map; ganha: sem mudar o Floci; perde: depende de qual endereço de uma tarefa com três containers o Floci registra e de quando, também não provado, e fica sujeito ao defeito dos registros mortos.
- **Escolhida**: 1. O marco A confirma com os smokes dos workers; se falhar, a 2 entra no lugar, com nova entrada aqui.
- **Fonte**: documentação do Floci 2.6.0 (`docs/services/ecs.md`, "Same-task localhost for awsvpc tasks" e "Service discovery").

### Recursos da tarefa do servidor (20/12/2026, por volta das 14:16)

- **Opções**: 512 CPU e 1024 MiB (o par Fargate do `run-worker`) ou 1024 e 2048 (o da prova). **Escolhida**: 512 e 1024; a prova mediu o servidor em até 104 MiB com carga, e os dois containers do `admin-tools` só rodam na partida. **Fonte**: seção "Resultado do passo 0".

### Como rodar o marco A (20/12/2026, 14:24)

- **Questão**: o marco A põe os workers no servidor novo sem o `reset`, com o state copiado do checkout principal (entrada "State do Terraform na worktree"). Três pontos pedem escolha.
- **Parâmetros `temporal/*` do bootstrap**: o `ssm-contract` não sobrescreve parâmetro existente, e o `03-temporal.sh` os publica a cada `infra-local:up`. Opções: 1) tirar o `03-temporal.sh` já (é do passo 9) e apagar os dois parâmetros antes do `apply` do `temporal`; ganha: um dono só, já no marco; perde: nada, o `temporal` do compose não lê o SSM. 2) `terraform import` dos dois parâmetros; perde: um passo que o `reset` do passo 10 torna inútil. Escolhida: 1.
- **Tag das imagens dos workers**: as mudanças em `apps/backend` (scripts, `FlociProfile` e o `%dev` do `application.properties`, que não entra no perfil do container) sujam a tag de `image-tag.sh`. Opções: 1) `IMAGE_TAG=sha-7e69aa3`, a tag no ar, no `apply` do `services` e no `promote`; ganha: o marco mede só o servidor novo; perde: a imagem não tem o `%dev` novo, sem efeito no container. 2) construir e publicar as imagens agora; perde: um build Java e um Go a mais, que o passo 10 refaz com a tag final. Escolhida: 1.
- **Applies um a um** (`platform`, `data`, espelho, `temporal`, `services`) em vez do `local:provision`, para isolar a falha de cada camada no primeiro uso; o `local:provision` inteiro roda no passo 10.
- **Fonte**: `infra/terraform/modules/ssm-contract/main.tf` (sem `overwrite`); `infra/local/init/floci/bootstrap.sh` (roda os `NN-*.sh`); `tools/container/image-tag.sh` (`IMAGE_TAG` sobrescreve); `aws ecs describe-task-definition` (os dois workers em `sha-7e69aa3`).

### Contornos achados no marco A (20/12/2026, 14:36)

- **`aws_ssm_parameter` sensível no `for_each`**: o `plan` do `data` recusou o `for_each` das regras do security group, porque o `value` do data source é sensível. Opções: 1) ler `insecure_value`, que o provider oferece para `String`; ganha: sem `nonsensitive()` nem contorno; perde: nada, o contrato só tem identificadores. 2) `nonsensitive()`, como o env `services` faz com o `aws_ssm_parameters_by_path`; perde: esconde a marca à mão. Escolhida: 1.
- **Diferença perpétua da regra do security group**: depois do `apply`, o `plan` mostrou `referenced_security_group_id` "000000000000/sg-..." contra "sg-...". É o mesmo defeito que o módulo `network` contorna (`WORKAROUND(floci-2.6.0)`, `sg_reference_account_id`). Opções: 1) o mesmo contorno no `rds-postgres`, por variável nula na AWS, com teste; 2) `ignore_changes`; perde: esconderia uma troca real do SG de origem. Escolhida: 1.
- **Fonte**: saída do `pnpm nx run infra-local-data:plan` (14:28 e 14:33); `infra/terraform/modules/network/variables.tf`.

### Falha no marco A: `dependsOn` sem rede da VPC no Floci (20/12/2026, 14:44)

- **O que houve**: o `apply` do `temporal` caiu no circuit breaker. As três tarefas pararam com "Container 'temporal' did not start because container 'schema' did not reach SUCCESS within 120 seconds"; o `schema` partiu e ficou 2 minutos sem saída nem fim, esperando o Postgres. No log do Floci 2.6.0, o auxiliar de rede da tarefa só entra na rede da VPC depois de todos os containers partirem ("Attached container ... to VPC network" vem depois do "Started container" do worker). Enquanto um `dependsOn` espera, a tarefa não tem a rede da VPC, e o banco, que pela D3a só responde nela, fica fora de alcance: a espera nunca termina. De dentro de uma tarefa já de pé, o nome do RDS resolve (10.20.0.10) e a 5432 responde.
- **Opções**: 1) contorno desligável por variável no módulo (`WORKAROUND(floci-2.6.0)`): no Floci, sem `dependsOn`; o servidor parte por um script que tenta de novo até o schema existir (o servidor sai em 1 s sem ele) e repassa o SIGTERM, e o `namespace` espera o servidor saudável no próprio laço; na AWS, o `dependsOn` do desenho da D4; ganha: o desenho da D4 vale na AWS, e o Floci sobe sem tarefa em laço (o container fica de pé, sem registro morto no Cloud Map); perde: um script de partida e dois modos para testar. 2) o banco pelo proxy do Floci (`floci:<porta do proxy>`), alcançável antes da rede da VPC; perde: desfaz a D3a e põe um endereço só do local no contrato. 3) o schema numa tarefa avulsa (`RunTask`) antes do serviço, por `local-exec` ou script; perde: o que a D4 descartou (provisioner, ordem fora do Terraform, nada refeito no reinício).
- **Escolhida**: 1, com a variável `start_order` (`depends_on`, padrão, ou `retry`), o env local em `retry`.
- **Fonte**: `aws ecs describe-tasks` das tarefas paradas; log do Floci das 17:25 e das 17:35 a 17:38 UTC; `docker run` na imagem `temporalio/server:1.32.4` (só o `temporal-server` em `/usr/local/bin`, sem schema).

### Ajustes do marco A no servidor (20/12/2026, 14:50)

- **Atributo de busca logo depois do namespace**: com o modo `retry`, o servidor subiu na terceira tentativa, depois do schema, e o `namespace` criou o namespace, mas o atributo pedido em seguida falhou com "Namespace process-platform-local is not found": o namespace novo leva alguns segundos para entrar no cache do servidor. Opções: 1) o atributo no mesmo laço de nova tentativa do script; 2) uma espera fixa antes do atributo; perde: um tempo chutado. Escolhida: 1. Na tarefa seguinte, o namespace já existia e o atributo foi criado na primeira volta.
- **Achado, sem mudança**: com 100/0, o Floci 2.6.0 partiu a tarefa nova (17:48:41 UTC) antes de parar a velha (17:48:45), e os dois servidores conviveram por cerca de 4 s contra o mesmo banco. Na AWS, o ECS para a velha antes, com `maximumPercent` 100. Fica registrado no README do módulo; a D10 segue, porque o efeito no local é curto e o servidor do Temporal aceita mais de um nó no mesmo banco.
- **Fonte**: `docker logs` dos containers `namespace` das tarefas `a47a1fe8` e `707a6b5b`; log do Floci das 17:48 UTC.

### Tag das imagens no marco A: troca depois de falha (20/12/2026, 14:54)

- **O que houve**: com `IMAGE_TAG=sha-7e69aa3` (entrada "Como rodar o marco A"), o `run-worker` subiu no servidor novo, mas o `activity-worker` não: o ECR do Floci não tem `process-platform-activity-worker:sha-7e69aa3` ("manifest unknown"), e o circuit breaker voltou a tarefa à revisão anterior, ainda em `temporal:7233`. A falha já existia: a imagem que rodava era a `sha-2d18f34-dirty-a2b2c3`, do cache local do Docker, e o deploy das 03:49 nunca publicou a do `activity-worker` com a tag nova. Achado de ambiente, fora do escopo da #39.
- **Opções**: 1) construir e publicar as duas imagens com a tag real da worktree (`image-tag.sh`), aplicar o `services` sem `IMAGE_TAG` e fazer o `promote` com ela; ganha: o fluxo do passo 10 (imagens publicadas antes, D11) já no marco, e o `%dev` novo na imagem; perde: um build Java e um Go agora. 2) republicar a imagem local `sha-2d18f34-dirty-a2b2c3` com a tag `sha-7e69aa3`; perde: a tag passaria a nomear um conteúdo que não é o dela.
- **Escolhida**: 1.
- **Fonte**: `aws ecs describe-tasks` (motivo "Status 404 ... manifest unknown"); `aws ecr describe-images --repository-name process-platform-activity-worker`; `docker image inspect 900d3c6632d4`.

## Resultado do marco A (20/12/2026, 14:25 a 15:28)

Workers no servidor novo, com o `temporal` do compose ainda no ar (sem uso).

- **Floci** recriado da worktree com `FLOCI_SERVICES_RDS_ENDPOINTS_IN_VPC` e `FLOCI_SERVICES_ECS_SHARED_TASK_NETWORK`: as tarefas dos workers voltaram com o auxiliar de rede (`floci-aws-process-platform-netns-<tarefa>`), e o IP delas na `process-platform-floci` passou a ser o do auxiliar.
- **L1**: 14 recursos novos (namespace do Cloud Map, dois repositórios do ECR e os parâmetros), nada alterado. **L2**: banco em 1m20s, `plan` vazio depois do contorno do security group.
- **Espelho**: `process-platform-temporal-server:1.32.4` e `process-platform-temporal-admin-tools:1.32.4` no ECR do Floci.
- **L4 `temporal`**: no modo `retry`, o servidor subiu na terceira tentativa, depois do schema; o `namespace` criou o namespace (retenção de 24h) e o `workspaceId`. `temporal-address.sh` devolve o IP da tarefa em cerca de 4 s.
- **Workers**: imagens `sha-c233694-dirty-4af2c7b0daa6` construídas e publicadas; o `services` trocou só o `TEMPORAL_ADDRESS` (para `temporal.local.process-platform.internal:7233`), e os dois subiram nele.
- **`promote`**: a versão do `run-worker` ficou corrente no namespace (Worker Versioning funciona com o dynamic config escolhido).
- **Smokes**: `run:smoke` (42 s), `run-worker:smoke` (13 s, com `HEALTH_URL` no IP do auxiliar), `run-worker:smoke:activities` (147 s) e `access:smoke:workspace-deletion` (163 s) passaram. O `run:smoke:journey` fez as 49 conferências sem falha e chegou à última linha do script, mas o limite de 900 s que pus no comando o cortou na limpeza final (a da manhã, no servidor antigo, levou 12m51s). Roda de novo no passo 10, sozinho e com limite maior.

### Retirada do compose (20/12/2026, 15:29)

- **Container antigo**: sem o serviço `temporal` no compose, o container que já rodava vira órfão do projeto. Opções: 1) `--remove-orphans` no `up` do `infra-local`; ganha: o `up` deixa o ambiente igual ao compose; perde: nada, o `floci-bootstrap` roda com `run --rm` e não é órfão. 2) deixar o container e avisar; perde: um servidor antigo no ar, sem uso. Escolhida: 1. O volume `temporal-data` do Compose anterior (o SQLite antigo) fica no Docker: o `down -v` só apaga volume declarado no compose. Vai no relato e no PR, para remoção à mão, e não no README (é passo de uma vez só).
- **`status`**: a saúde do Temporal passa a ser `bash scripts/temporal-cli.sh operator cluster health`, pelo servidor do ECS.
- **Fonte**: `infra/local/project.json` (alvos `up`, `down`, `reset` e `status`); `docker compose down --help`.

### Como rodar o passo 10, do zero (20/12/2026, 15:30)

- **Ordem do zero**: o `plan` do `services` exige `process/api/base-url`, que o deploy do `process` (Serverless) publica, e o push das imagens exige os repositórios do L1. Opções: 1) `reset`; `platform`; imagens (workers e espelho do Temporal); `data`; `temporal`; os deploys das Lambdas na ordem das consultas pelo SSM (`access`, `access-consumer`, `process`, `task`, `board`, `board-consumer`, `run`, `run-consumer`, `task-consumer`, `integration`, `integration-consumer`, `backoffice-bff`); `services`; e então o `local:provision` inteiro, que tem de passar sem mudança; ganha: prova cada camada do zero e o encadeamento do `local:provision` sobre ela; perde: o `local:provision` sozinho não é o primeiro passo (a ordem já era assim antes da #39, pelo guia). 2) só o `local:provision` depois do `reset`; perde: falha no `services` por falta do `process`, sem relação com a #39.
- **Segunda volta**: o `reset` apaga os volumes `floci-aws-process-platform-*`, então o banco novo não reaproveita volume nem senha. A segunda volta vira o `local:provision` de novo, que tem de sair sem mudança, em vez de um segundo `reset`.
- **Volumes que sobraram das provas**: o `reset` apagaria também os volumes do RDS que terminam em `49A31540ED7147B38C222215-1a713b` (prova de hoje) e `...C6C2AC4375A64ACA99150BB2-382fc6` (prova de 02/12), que deixei de fora da autorização (entrada das 13:56). Opções: 1) rodar os comandos do alvo `reset` um a um, poupando esses dois; 2) o alvo como está; perde: remove o que eu disse que ficaria para o mantenedor. Escolhida: 1.
- **Validação depois**: `promote`, os cinco smokes, `stop-task` do servidor com uma execução aberta e reinício do Floci (`docker restart`) com os smokes rápidos de novo; o `journey` roda sozinho, com limite de 30 minutos.
- **Fonte**: `infra/terraform/envs/local/services/main.tf` (postcondition) e `services.auto.tfvars` (`PROCESS_BASE_URL`); `infra/local/project.json` (alvo `reset`); `grep` das consultas `*/api/base-url` nos `serverless.yml`.

### Ordem do zero no guia de implantação (20/12/2026, 15:45)

- **Questão**: a D11 lê o critério "sobe tudo do zero" pelo guia de ordem de implantação, e o passo 10 mostrou que a ordem do guia não sobe do zero, já antes da #39: o `local:provision` vem antes dos deploys, mas o `plan` do `services` exige o `process/api/base-url`, que só o deploy do `process` publica (é o único parâmetro de Serverless que os workers leem), e o push das imagens exige os repositórios do L1.
- **Opções**: 1) corrigir a sequência do guia para o zero, com o espelho do Temporal: `reset`, `platform`, imagens dos workers e do Temporal, `deploy access` e `deploy process`, `local:provision`, `promote`, e os demais deploys, com o `access-consumer` depois do worker, como o guia já pede; ganha: o critério reproduzível por quem lê o guia; perde: um trecho do guia fora do Temporal muda junto. 2) só acrescentar o espelho do Temporal; perde: o guia segue sem subir do zero, e o critério da #39 fica sem fonte reproduzível.
- **Escolhida**: 1. Atualizo também o "Estado atual" e a lista de projetos do guia, que não citavam o `infra-local-data`.
- **Fonte**: `infra/terraform/envs/local/services/services.auto.tfvars` (parâmetros dos workers); passo 10 (deploys em ordem); `docs/guides/ordem-de-implantacao.md`, linhas 5, 58 a 74 e 105.

## Resultado do passo 10 (20/12/2026, 15:31 a 16:10)

- **Do zero**: `reset` (com os dois volumes das provas poupados); `platform` (94 recursos); imagens dos workers e espelho do Temporal; `data` (171 recursos, 128 s); `temporal` (9 recursos, 37 s; o servidor subiu sozinho, com o schema, e o atributo de busca pegou na segunda tentativa); os 12 deploys das Lambdas (de 22 s a 39 s cada); `local:provision` inteiro (246 s); e o `plan` dos quatro envs sem mudança.
- **Validação**: `promote` ok; `run-worker:smoke` (15 s), `run-worker:smoke:activities` (183 s) e `access:smoke:workspace-deletion` (170 s) passaram. O `run:smoke` falhou em 2 de 26 conferências (500 no lugar de 403) na primeira volta: a API do `run` estourou os 5 s da chamada ao `access` (`GET /me`), frio logo depois do deploy, sem relação com o Temporal (a API do `run` não fala com ele). Rodado de novo, sozinho, uma vez, com carga 1,9: 24 de 24, 46 s. Fica como achado fora do escopo: o primeiro pedido depois de um deploy pode passar do prazo de consulta ao `access`.
- **Troca da tarefa do servidor** (`stop-task`, 16:05): tarefa nova em 6 s, servidor saudável em 12 s, e uma execução aberta (`gh39-open-1`) seguiu `RUNNING`.
- **Reinício do Floci** (`docker restart`, 16:05): saudável em 23 s; o banco subiu antes das tarefas, o servidor partiu sem nova tentativa (o schema já existia) e ficou saudável 9 s depois; a execução aberta seguiu `RUNNING`; os workers voltaram. `run-worker:smoke` (17 s) e `run-worker:smoke:activities` (192 s) passaram. O `run:smoke` repetiu as 2 falhas de partida a frio da API do `run` (o `access` leva de 5,0 s a 6,6 s para partir, medido no log dele, com carga entre 3 e 4) e passou na segunda volta, aquecido (24 de 24, 42 s). As mudanças da #39 não tocam as Lambdas nem a rede delas: as duas opções novas do compose valem para o RDS e para as tarefas ECS.
- **Jornada** (`run:smoke:journey`, sozinha, limite de 30 minutos): 49 conferências, nenhuma falha, 16m13s, com carga entre 3 e 4. A da manhã, no `start-dev`, levou 12m51s; a diferença é uma amostra só, com a máquina mais carregada, e fica registrada como medida, sem ajuste.
- A execução aberta da prova (`gh39-open-1`) foi terminada no fim.

## Esteira local (20/12/2026, 16:34 a 16:58)

`pnpm format:check`, `node tools/ai/check-instructions.mjs`, `bash tools/lint-actions.sh`, `pnpm nx sync:check`, `pnpm nx affected -t lint` (10 tarefas), `-t typecheck`, `-t test` (360 s), `-t build`, `pnpm nx run run-worker:spotlessCheck` e `pnpm nx e2e backoffice-e2e` (16m20s) passaram, um por vez, pela trava e pelo `heavy-run`. Projetos afetados: `access`, `activity-worker`, `run-worker`, `backoffice-e2e`, `process-platform` e os cinco do `infra-local`.

### Definição nova do mantenedor durante a entrega (20/12/2026, 16:57)

- **O que veio**: "TODA a INFRA deve subir no floci, nada deve subir no host mesmo em desenvolvimento, criar issue e plano para garantir isso agora e nos futuros desenvolvimentos".
- **Questão para a #39**: a #39 tira o Temporal do compose e o põe no Floci, mas mantém o que já rodava no host em desenvolvimento (o modo dev do `run-worker`, agora com `TEMPORAL_ADDRESS` do `temporal-address.sh`, e o `flociTest`, que é teste e não serviço).
- **Opções**: 1) a #39 segue como está, e a definição nova vira issue própria, com o plano dela (inventário do que roda no host, rule, mecanismo de garantia e cada fluxo levado ao Floci), sem misturar os dois PRs; ganha: a #39 entra na `main` validada, e a mudança de fluxo de desenvolvimento tem plano e decisões próprios; perde: o README do `run-worker` descreve por um tempo o modo dev no host, que a issue nova retira. 2) estender a #39; perde: mistura uma mudança de processo, ainda sem plano aprovado, num PR validado do zero.
- **Escolhida**: 1. A issue nova cita a #39 como base.
- **Fonte**: mensagem do mantenedor (16:57); `apps/backend/run/worker/README.md` (modo dev); `apps/backend/backoffice-bff/README.md` e `apps/frontend/backoffice/README.md` (`pnpm nx serve backoffice-bff` no host).

### Push recusado pelo `pre-push` (20/12/2026, 17:15)

- **O que houve**: o hook `pre-push` (`nx affected -t lint typecheck test`) falhou só no `backoffice:test` (86 de 87 tarefas passaram), depois de 10m54s, com carga de 4,5. O painel só entrou no `affected` porque o `next dev` do e2e reescreveu `apps/frontend/backoffice/next-env.d.ts` (os imports de `.next/types` viraram `.next/dev/types`), arquivo gerado que o próprio Next marca como "não editar", e que não faz parte da #39.
- **Opções**: 1) restaurar o arquivo pelo git e repetir o push, com o painel fora do `affected`; ganha: o hook confere só o que a #39 mudou; perde: nada, o arquivo volta ao versionado. 2) commitar o arquivo; perde: leva ao PR uma mudança do modo dev, que o build reescreve de volta. 3) repetir o push com o arquivo alterado; perde: a suíte do painel de novo sob disputa de CPU, a falha que o `AGENTS.md` descreve.
- **Escolhida**: 1.
- **Fonte**: log do push (`NX 87 tasks: 86 succeeded ... 1 failed`, `backoffice:test 10m 54s`); `git diff apps/frontend/backoffice/next-env.d.ts`.

## PR (20/12/2026, 17:16 em diante)

- Push da branch com o `pre-push` verde (82 de 82 tarefas, 73 do cache), depois de restaurar o `next-env.d.ts`.
- PR [#54](https://github.com/mateusmacedo/process-platform/pull/54) aberto em rascunho pelo `tools/ai/github/pr-create.mjs`, com o título `feat(infra-local): [GH-39] run the temporal server on the floci ecs and rds`, as labels `Improvement`, `area:infra` e `area:run`, a milestone `Transversal` e o Project em `In Progress`.
- A definição nova do mantenedor (16:57) virou a issue [#53](https://github.com/mateusmacedo/process-platform/issues/53) (Improvement, Transversal, P1, estimativa 13), com o plano em revisão pelo mantenedor; o plano e o relatório dela ficam em arquivos próprios (`GH-53-...`) quando o trabalho começar.
- Análise local do Sonar no PR 54 (`tools/sonar/analyze-branch.sh --pull-request 54`, pelo `heavy-run` com 6 GB, 1476 s): quality gate `OK`; confiabilidade, segurança, manutenibilidade e revisão de hotspots em A no código novo; duplicação nova de 0%; nenhum achado aberto e nenhum hotspot a revisar.
- Este registro entra num commit só de Markdown; a análise roda de novo com `--analysis-only` no commit novo antes do `gh pr ready`, para a esteira ver a cabeça do PR analisada (rule `local-ci-first`).

### Revisão antes do `ready` (20/12/2026, 17:56)

- **Fonte**: revisão independente pedida antes de marcar o PR como pronto. Cada ponto aceito entra abaixo com a escolha.
- **Ordem do zero no guia**: a sequência escrita às 15:45 põe `deploy access` e `deploy process` antes do `data`, e os dois leem o L2 no SSM; a validada foi `platform`, imagens, `data`, `temporal`, os deploys, `services`. Opções: 1) o guia na ordem executada; 2) rodar a ordem escrita; perde: ela quebraria no primeiro deploy. Escolhida: 1.
- **Espera entre o `temporal` e o `services`**: no Floci, o `wait_for_steady_state` volta assim que a tarefa parte, antes de o namespace existir (o `apply` do marco A voltou em 3 s), e o código dos workers não deixa claro se partir sem namespace é fatal. Opções: 1) alvo `infra-local-temporal:smoke`, no modelo do `infra-local-platform:smoke`, que espera o namespace e o `workspaceId` pelo `temporal-cli.sh`, no `local:provision` entre os dois applies; ganha: a corrida deixa de depender do tempo; perde: um script a mais. 2) confiar na nova tentativa do ECS; perde: o `local:provision` pode sair com `EXIT=0` e worker fora do ar, como o `activity-worker` com a imagem ausente. Escolhida: 1.
- **Itens da esteira que faltaram**: `pnpm nx affected -t fmt` e `-t validate`, `pnpm nx validate infra-local` e `gofmt -l`; e uma busca com pastas ocultas (`.github`). Rodam antes do commit.
- **Caminhos alterados e não executados**: `prove-start.sh` (`flociTest`), `docker:run` com o `container-env.sh`, `infra-local:status` e `infra-local:probe` rodam agora; o `local:destroy` não roda (apagaria o ambiente validado) e fica declarado no PR.
- **`run:smoke` a frio**: uma volta a frio com a máquina ociosa, depois de reiniciar o Floci; se falhar com carga baixa, bloqueia. O corpo do PR ganha a ressalva e o tempo da jornada.
- **Agente `security`**: roda sobre o diff (o gatilho do projeto vale para `infra/`, role IAM e segredo).
- **Pós-merge**: o rebase muda o SHA e a tag dos workers; a partir da `main`, `docker:build`, `docker:push-floci`, `local:provision`, `promote` e os smokes rápidos, junto da cópia do state.

### Achados do agente `security` (20/12/2026, 18:06)

Retorno lido às 18:05 (auditoria do diff até `d0ed42b8e`, somente leitura). Pela rule `github-tracking`, o achado de verificação é corrigido na causa antes do merge.

- **1, média, injeção no `temporal-address.sh`**: a porta (do SSM) e o IP (do Cloud Map) entram num `bash -c` montado por texto, e o nome e o namespace numa consulta JMESPath; o Floci não autentica, então quem grava no SSM roda comando no host. Opções: 1) validar porta, IP e nomes por expressão e passar os valores por argumento ao `bash -c`; 2) trocar o teste de conexão por `nc`; perde: depende de uma ferramenta a mais no host. Escolhida: 1.
- **2, banco aberto ao security group de todos os serviços**: opções: 1) security group próprio do servidor do Temporal no L1 (fundação de rede, publicado em `platform/temporal-security-group/id`), com a 7233 aberta só ao security group dos serviços, o servidor nele e o banco aceitando só ele; ganha: privilégio mínimo, na ordem de camadas do ADR 0009 (o L2 lê o L1); perde: um security group e duas regras a mais, sem efeito medível no Floci, que não aplica security group por padrão. 2) security group criado no env `temporal`; perde: o L2 dependeria do L4. Escolhida: 1.
- **3, espelho só pela tag**: num repositório IMMUTABLE, um digest novo com a mesma tag não seria publicado, sem aviso. Opções: 1) a tag do espelho leva o começo do digest (`<tag>-<12 do digest>`), no `image.sh` e no Terraform; ganha: digest novo vira tag nova; perde: a tag do ECR fica mais longa. 2) referenciar o `@sha256:` do ECR na tarefa; perde: o digest do espelho não é o da origem (o push grava o manifest da plataforma local). Escolhida: 1.
- **4, senha no state**: opções: 1) atributos só de escrita (`password_wo` no RDS, `secret_string_wo` no segredo) com a senha num `ephemeral "random_password"` e uma versão para a troca; ganha: a senha fora do state; perde: trocar a senha passa a ser subir a versão. 2) `manage_master_user_password`; perde: o segredo vira JSON, que o `valueFrom` com chave não tem prova no Floci (D3b). Escolhida: 1, se o provider e o Floci aceitarem; senão, nova entrada aqui. Isto revê a D3b na parte do state.
- **5, o que vale para outros ambientes** (TLS com o banco e no frontend, autorizador, usuário mestre, subnets públicas, rotação): não há ambiente fora do local (`AGENTS.md`, "Roadmap não é realidade"). Opções: 1) registrar no README do módulo como pré-requisitos da conta AWS; 2) implementar agora; perde: código que supõe um ambiente que não existe. Escolhida: 1.
- **6, confiança da role sem `aws:SourceAccount` e `aws:SourceArn`**: escolhida a correção, com as duas condições a partir da conta do provider. Sem alternativa a comparar.
- **7, imagem do `temporal-cli.sh` sem validação**: escolhida a mesma expressão `tag@digest` do Terraform antes do `docker run`.
- **8, `nonsensitive` em todo o prefixo do SSM no env `temporal`**: escolhido tirar a marca só das chaves que o env usa. O `wait-namespace.sh`, ainda sem commit, ganha a mesma recusa de endpoint fora do loopback dos outros scripts.
- **Não verificado pelo agente**: se o Floci aplica security groups (não, por padrão, `infra/terraform/README.md`), e se a imagem do servidor grava a configuração com a senha no log; confiro no log da tarefa.

### Como validar as correções de segurança (20/12/2026, 18:12)

- **Questão**: as correções mudam o L1 (security group novo), o L2 (regra do banco e a senha só de escrita, que troca a senha), o espelho (tags novas) e o L4 (tarefa nova). O ambiente no ar foi validado do zero antes delas.
- **Opções**: 1) aplicar camada por camada sobre o ambiente no ar, com o `smoke` do `temporal`, o `plan` vazio dos quatro envs e os smokes rápidos, e repetir a subida do zero inteira depois do merge, a partir do checkout principal (que precisa mesmo das imagens com a tag do commit da `main`); ganha: a troca de senha e de security group é provada como mudança, e o zero é provado no código final, no lugar onde o state vai ficar; perde: o zero do código final só depois do merge. 2) um segundo `reset` agora; perde: mais 45 minutos, e o pós-merge pede de novo build, push e `local:provision`.
- **Escolhida**: 1. Com o zero feito do checkout principal, o state da worktree não precisa ser copiado para lá (a entrada "State do Terraform na worktree" muda nesse ponto: o state do checkout principal nasce do zero no pós-merge).
- **Fonte**: achados do agente `security` (18:05); entrada "Revisão antes do `ready`".

### Resultado das correções (20/12/2026, 18:10 a 18:30)

- **Esteira extra**: `pnpm nx affected -t fmt` (4 tarefas) e `-t validate` (9, com o `infra-local:validate`) passaram; `gofmt -l` vazio; nenhuma menção ao Temporal em `.github` (`rg --hidden`). `infra-local:status` (`SERVING`) e `infra-local:probe` (504 s, saída 0) passaram, este com as duas opções novas do compose.
- **Aplicado sobre o ambiente no ar**: `platform` (4 recursos: o security group do Temporal e as regras), `data` (a regra do banco trocada para o security group novo; o segredo e a senha do banco trocados pelos atributos só de escrita, 1m21s no RDS; o state ficou sem `password` e sem `secret_string`, e o `random_password` saiu), o espelho com as tags novas (`1.32.4-2626fe0b9d50` e `1.32.4-23566c9013ff`) e o `temporal` (tarefa nova, `schema` com a senha nova, servidor sem nova tentativa). O log do servidor não cita a senha. `plan` sem mudança no `platform`, no `data` e no `temporal`; o do `services` só troca a tag das imagens dos workers para `sha-d0ed42b` (a regra do `image-tag.sh` segue a `HEAD`), publicada no pós-merge com o commit da `main`.
- **Reinício do Floci e smokes**: `infra-local-temporal:smoke` na primeira tentativa; `run:smoke` a frio, com carga de 2,6, 24 de 24 em 48 s (as falhas a frio de antes vieram com carga entre 3 e 4); `run-worker:smoke` (12 s) e `run-worker:smoke:activities` (139 s) passaram.
- **`flociTest` (`prove-start.sh`)**: 27 testes, 26 passaram. O `FlociForEachTest.keepsTwoItemTasksOpenUntilTheLastAndAlignsTheResult` falhou com `NullPointerException` (linha 108): o teste lê todo item da tabela do `task` sob o prefixo da execução como tarefa, e as linhas do histórico (`sk` `ACTIVITY#...`, tipos `task.opened.v1` e `task.closed.v1`) não têm `form`. Essas linhas entraram em 15/12 (`370b07715`, "serve the change log and the history of tasks"), depois da última mudança do teste (12/12, `9708fa361`): falha anterior à #39, sem relação com o Temporal. Opções: 1) relatar e deixar para correção própria; 2) corrigir aqui; perde: mexe num teste do `task` fora do escopo (rule `process-enforcement`: o que já falhava é reportado). Escolhida: 1.
- **`docker:run` do `activity-worker`** com o `container-env.sh` novo: o endereço veio do `temporal-address.sh` (`172.20.0.7:7233`), e o worker partiu na fila `activity-standard` do namespace `process-platform-local`; parado depois de 25 s.

## Depois do merge (20/12/2026, 18:57 em diante)

PR [#54](https://github.com/mateusmacedo/process-platform/pull/54) com os 12 checks do CI verdes de primeira (Format, Checks, E2E, Análise do SonarQube Cloud, PR rules, actionlint, CodeQL e labels), mesclado por rebase em 20/12/2026, 18:57 (`40bf619fa`); a #39 fechou e o Project foi a `Done`. Este registro entra pela issue [#55](https://github.com/mateusmacedo/process-platform/issues/55), porque a `main` só muda por PR.

### Worktree e branch da #39 (20/12/2026, 18:58)

- Removidas pela rule `github-tracking`, depois de conferir `git status --short` vazio e `git cherry -v origin/main` com os 23 commits em `-`: a pasta para a lixeira, `git worktree prune` e `git branch -D` (a branch estava em `c0c40aa4b`). O daemon do Nx dela foi parado antes. Sem alternativa: a rule manda remover.

### Subida do zero a partir da `main` (20/12/2026, 18:58)

- **Questão**: como deixar o ambiente local no código da `main` e com o state no checkout principal (o state de lá, copiado às 14:07, ficou obsoleto com o `reset` das 15:31).
- **Opções**: 1) a subida do zero do guia a partir do checkout principal: `reset` (de novo poupando os dois volumes das provas), os states antigos para a lixeira (com cópia de segurança em `/tmp/claude-backups/`), `platform`, imagens dos workers com a tag do commit da `main` (`sha-40bf619`), espelho do Temporal, `data`, `temporal` e o `smoke` dele, os deploys do `access` e do `process`, `local:provision`, `promote` e os demais deploys; ganha: o zero provado no código final, na ordem do guia, e o state no lugar certo; perde: cerca de uma hora. 2) copiar o state da worktree para o checkout principal; perde: o ambiente seguiria com as imagens da tag suja e sem a prova do zero do código final. Escolhida: 1 (já prevista na entrada das 18:12).
- **Correção de percurso**: o script parou no passo que manda os states para a lixeira, porque o `ls` sem arquivo (o resultado esperado) sai com 2 sob `pipefail`; os states já tinham saído, e a cadeia foi retomada da plataforma às 18:59.
- **Fonte**: `docs/guides/ordem-de-implantacao.md` (sequência do zero); entrada "Como validar as correções de segurança".
- **Resultado** (18:59 a 19:16, a partir do checkout principal na `main` em `40bf619fa`): `platform` (107 s), `docker:push-floci` do `run-worker` (79 s) e do `activity-worker` (23 s) com a tag `sha-40bf619`, espelho do Temporal (41 s), `data` (124 s), `temporal` (41 s), `infra-local-temporal:smoke` (18 s), deploys do `access` e do `process`, `local:provision` (262 s, com o `smoke` do `temporal` no meio), `promote` (18 s) e os outros 10 deploys (de 23 s a 27 s cada), todos com saída 0, na ordem do guia.
- **Smokes depois do zero na `main`** (19:16 a 19:35, carga de 2,1 a 2,6): `run:smoke` a frio, 24 de 24 em 44 s; `run-worker:smoke` (17 s); `run-worker:smoke:activities` (133 s); `access:smoke:workspace-deletion` (120 s); `run:smoke:journey`, 49 conferências em 13m04s (a da manhã, no `start-dev`, levou 12m51s; os 16m13s de antes vieram com carga entre 3 e 4). Todos sem falha.
- **State**: o do checkout principal nasceu do zero nesta subida; os antigos estão na lixeira e em `/tmp/claude-backups/`. Os volumes das provas (`...49A31540ED7147B38C222215-1a713b` e `...C6C2AC4375A64ACA99150BB2-382fc6`) e o `temporal-data` do Compose anterior seguem no Docker para o mantenedor decidir.

### Análise local do Sonar do PR #56 (20/12/2026, 19:55)

- **Definição nova do mantenedor** (19:53): "análise do sonar deve rodar apenas sobre o delta da entrega nunca sobre tudo quando local". A análise completa que eu tinha começado para o PR #56 foi parada na hora (o escopo do `heavy-run` foi encerrado antes do envio ao SonarQube Cloud).
- **Questão**: como fazer a etapa local do Sonar do PR #56 sob a definição nova, se o `tools/sonar/analyze-branch.sh` ainda não tem modo de delta (ele testa todos os projetos e analisa `apps`, `infra`, `packages` e `tools` inteiros, `sonar-project.properties`, linha 12).
- **Opções**: 1) o delta do PR #56 são dois Markdown em `plans/`, fora do `sonar.sources`: não há o que o Sonar analise nele, então a etapa local fica sem escopo e o PR segue para o `ready`, com a análise do CI como protocolo; ganha: cumpre a definição sem esperar uma mudança de ferramenta; perde: nada analisável fica de fora. 2) esperar o modo de delta do script; perde: segura um PR só de documentação por uma mudança de ferramenta ainda sem plano aprovado. 3) a análise completa; perde: contraria a definição.
- **Escolhida**: 1. O modo de delta do script e a rule `local-ci-first` viram issue e plano próprios.
- **Fonte**: mensagem do mantenedor (19:53); `git diff --stat origin/main...HEAD` do PR #56; `tools/sonar/analyze-branch.sh` e `sonar-project.properties`.

### Falha transitória do CI do PR #56 (20/12/2026, 19:59)

- **O que houve**: na primeira rodada, as execuções do CI, do SonarQube, do actionlint e do `PR rules` do PR #56 vieram canceladas ou puladas (`gh run list`: todas criadas às 22:55:36 e 22:55:37 UTC), e os checks do PR ficaram em `skipping`. O push do último commit (com o PR ainda em rascunho, cujos workflows pulam) e o `gh pr ready` saíram no mesmo segundo, e o grupo de concorrência do workflow cancelou a execução do `ready_for_review` em favor da do `synchronize`, que pulou por ser rascunho. No PR #54 houve intervalo entre os dois, e a esteira passou de primeira.
- **Opções**: 1) voltar o PR a rascunho e marcar pronto de novo, para um evento `ready_for_review` sozinho; 2) `gh run rerun` das execuções canceladas; perde: rodaria de novo a do evento cancelado, sujeita ao mesmo grupo. Escolhida: 1; às 22:59 UTC, os 12 checks passaram.
- **Passo de processo** (rule `local-ci-first`): depois do push para um PR em rascunho, esperar as execuções do push terminarem (`gh run list --branch <branch>`) antes do `gh pr ready`. Fica neste relatório; a #57, que revê a rule `local-ci-first`, leva o passo à rule.
- **Fonte**: `gh run list -R mateusmacedo/process-platform --branch docs/GH-55-gh39-post-merge-record`.

### Corpo do PR #54 corrigido depois do merge (20/12/2026, por volta das 20:08)

- O corpo marcava o `flociTest` como feito sem a ressalva: o item foi escrito com o teste ainda rodando, e o resultado foi 26 de 27, com o `FlociForEachTest` falhando por causa anterior à #39. Também dizia 5 runs no `rds-postgres`, em vez de 6. Corrigido pelo `gh api -X PATCH`, com a ressalva e a contagem certa. Sem alternativa: o registro do PR precisa dizer o que aconteceu.

### `main` depois dos merges (20/12/2026, por volta das 20:16)

- `40bf619fa` (PR #54): CI, SonarQube e CodeQL verdes. `5f3707438` (PR #56): CI e CodeQL verdes, e o SonarQube da `main` ainda em andamento na conferência. Gate da `main` no SonarQube Cloud: `OK` (cobertura nova de 97,3%, duplicação nova de 0,7%, notas em A e hotspots revisados), sem achado aberto.
- **Achado, sem mudança**: o workflow `Issue rules` falha em todo PR (desde o da #46, pelo menos), porque roda o `check-issue.mjs` no número do PR como se fosse issue. Relatado ao mantenedor, fora do escopo da #39.
- **Imagens dos workers no ambiente local**: o ambiente roda `sha-40bf619`, a tag do merge da #39. A regra do `image-tag.sh` segue a `HEAD` mesmo em commit só de documentação, então o próximo `local:provision` sem `docker:push-floci` dos dois workers antes pede uma tag que não existe no ECR; a saída é o push dos dois, ou `IMAGE_TAG=sha-40bf619`.
