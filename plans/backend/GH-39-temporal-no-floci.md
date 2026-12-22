# GH-39. Servidor do Temporal como recurso do Floci (ECS e RDS)

Estado: concluído, PR [#54](https://github.com/mateusmacedo/process-platform/pull/54) mesclado em 20/12/2026 (`40bf619fa`) | Issue: [#39](https://github.com/mateusmacedo/process-platform/issues/39) (transversal, milestone `Transversal`) | Depende de: 03 (Temporal, [ADR 0029](../../docs/adr/0029-motor-de-execucao-temporal-auto-hospedado.md)) | Relatório: [GH-39-relatorio-de-decisoes.md](./GH-39-relatorio-de-decisoes.md)

## Objetivo

Tirar o servidor do Temporal do `infra/local/docker-compose.yml` e rodá-lo como os outros backends de container: serviço ECS no Floci (Terraform, L4), com o banco Postgres no RDS do Floci (Terraform, L2), o namespace e o atributo de busca `workspaceId` criados na implantação e o endereço e o namespace no SSM canônico. O ambiente local passa a seguir o caminho que o ADR 0029 decidiu para o destino.

## Estado atual (com evidência)

- Serviço `temporal` do compose: `temporalio/temporal:1.10.1` (servidor 1.32.2), `server start-dev` com SQLite no volume `temporal-data`, namespace e `workspaceId` pelas flags da partida, portas 7233 e 8233 só no loopback (`infra/local/docker-compose.yml:43-80`).
- O bootstrap publica `temporal/frontend/address` (`temporal:7233`) e `temporal/namespace/name` (`infra/local/init/floci/03-temporal.sh`); o env `services` resolve os dois para variável de ambiente dos workers no `apply` (`infra/terraform/envs/local/services/services.auto.tfvars`), e exige no SSM, já no `plan`, todo parâmetro que lê (postcondition em `services/main.tf:41`).
- Só o `run-worker` e o `activity-worker` falam com o Temporal; a API do `run` não (`apps/backend/run/README.md:5`, ADR 0040). A issue cita a API por engano.
- Usam o servidor pelo host (`localhost:7233` ou `docker compose exec temporal`): `smoke-local.sh` e `promote-version.sh` do `run-worker`, `smoke-workspace-deletion.sh` do `access`, o `flociTest` (`FlociProfile.java`), o perfil `%dev` do worker e os alvos `up` e `status` do `infra-local`.
- Terraform: 13 módulos, nenhum de banco; o `service-ecs` tem um container, uma porta, sem `command`, `secrets` nem `dependsOn`, e troca com 100/200 (`infra/terraform/modules/service-ecs/main.tf`). O provider do env `data` não tem `rds`.
- Não há provider Terraform para namespace e atributo de busca do Temporal auto-hospedado; a documentação oficial usa a CLI (`temporal operator`). O ADR 0029 diz "pelo Terraform".
- Floci 2.6.0 (fixado no compose): RDS com container real de Postgres, endpoint `localhost:<porta>` por padrão e endereço na VPC com `FLOCI_SERVICES_RDS_ENDPOINTS_IN_VPC`; Cloud Map para nomes de serviço ECS; tarefas recriadas no reinício (documentação do Floci 2.6.0, `docs/services/rds.md` e `ecs.md`). No repositório, a única prova do RDS é a da fundação (Postgres 17.4 pelo host, [00-fundacao.md](./00-fundacao.md)); nenhuma de tarefa ECS no RDS nem de reinício.
- Imagens do Temporal: `temporalio/auto-setup` está descontinuada; o caminho oficial é `temporalio/server` com um job de `temporalio/admin-tools` (`temporal-sql-tool`) para o schema (compose de Postgres de `temporalio/samples-server`).

## Escopo

### Infra (Terraform e SSM)

- L2: o banco Postgres do Temporal no RDS do Floci, com `prevent_destroy` e a senha no Secrets Manager (rule `security`).
- L4: o servidor do Temporal como serviço ECS, com endereço estável (D1) e o deploy sem dois servidores ao mesmo tempo (D10).
- Schema, namespace do ambiente e `workspaceId` criados na implantação, antes dos workers (D4).
- `temporal/frontend/address` e `temporal/namespace/name` publicados pelo Terraform no SSM canônico (D2), sem o `03-temporal.sh`.

### Ambiente local

- Sem o serviço `temporal` no compose, sem o volume `temporal-data` e sem as variáveis `TEMPORAL_*` do `.env.example`.
- Os usos do host passam a um caminho que alcança o servidor dentro do Floci (D5).
- `infra-local:local:provision`, as sondas e os smokes ajustados.

### Painel

Nenhuma tela: recurso só sistêmico (infraestrutura), fora da rule `frontend-delivery`.

### Documentação

ADR 0029 (o ambiente local e o "pelo Terraform"), ADR 0009 se a ordem dentro do L4 pedir exceção, `infra/local/README.md` e `AGENTS.md`, `infra/terraform/AGENTS.md` e `README.md`, READMEs do `run`, do `run-worker` e do `activity-worker`, `docs/guides/ordem-de-implantacao.md`, e a convenção de relatório transversal na rule `decision-report` e no índice dos planos.

## Fora de escopo

- Migrar execuções do SQLite para o Postgres: não há caminho, e o ambiente local recomeça vazio.
- Subir o Floci para a 2.7.0.
- O provider `temporalcloud` (só do Temporal Cloud).
- O deploy na AWS.

## Passos

- [x] **0. Prova no Floci, sem mudar código.** Feito em 20/12/2026, com a flag do endpoint do RDS na VPC também provada (decisão do mantenedor, 13:13); resultado no [relatório](./GH-39-relatorio-de-decisoes.md#resultado-do-passo-0-20122026-1251-a-1340). Recursos descartáveis, criados pela API do Floci e removidos no fim:
  - 0a. Instância RDS Postgres; conexão a partir de um container descartável na rede `process-platform-floci`, com o endpoint padrão e, se preciso, com o host do Floci; dados gravados mantidos depois de reiniciar o Floci.
  - 0b. Namespace privado do Cloud Map e um serviço ECS de teste com `serviceRegistries`; o nome resolvido a partir de outra tarefa.
  - 0c. `temporalio/server` 1.32.4 com o job do `admin-tools` contra o Postgres da prova; memória do servidor e do Postgres medida.
  - O reinício do Floci recria as tarefas dos workers; os smokes do ambiente rodam de novo no fim da prova.
- [x] **1.** Decisões: a D1 pelo mantenedor (Cloud Map, 13:56); da D2 em diante pelo assistente, pelo caminho recomendado, a pedido do mantenedor (13:56). Todas no [relatório](./GH-39-relatorio-de-decisoes.md).
- [x] **2.** Convenção do relatório transversal na rule `decision-report` e no índice dos planos (seção "Trabalho transversal").
- [x] **3. L1 (`platform`)**: namespace privado do Cloud Map na VPC, publicado em `platform/service-discovery-namespace/*`; repositórios `process-platform-temporal-server` e `process-platform-temporal-admin-tools` no ECR.
- [x] **4. L2 (`data`)**: subnet group, security group e instância Postgres 16.4 do Temporal; senha em `random_password` e no Secrets Manager; `temporal/database/*` no SSM. A flag `FLOCI_SERVICES_RDS_ENDPOINTS_IN_VPC` fixa no compose.
- [x] **5. L3 (imagens)**: espelho das imagens do servidor e do `admin-tools` no ECR do Floci, a partir de `tag@digest` fixado no env `temporal` e acompanhado pelo Renovate.
- [x] **6. L4 (`temporal`)**: env e projeto Nx `infra-local-temporal`, módulo `temporal-server` (containers `schema`, `temporal` e `namespace`, Cloud Map, `secrets`, troca 100/0, espera do serviço estável); publica `temporal/frontend/address` e `temporal/namespace/name`.
- [x] **7. Acesso do host (D5)**: `infra/local/scripts/temporal-address.sh`; smokes, `promote`, `smoke-workspace-deletion`, `flociTest`, `%dev` e `container-env.sh` por ele.
- [x] **8. Marco A**: `local:provision` com o servidor novo, os workers apontados para ele, o `promote` e os smokes verdes, com o `temporal` do compose ainda no ar; o que falhar ajusta o dynamic config.
- [x] **9. Retirada do compose**: serviço `temporal`, volume `temporal-data`, `TEMPORAL_*` do `.env.example`, `03-temporal.sh`, alvos `up` e `status` do `infra-local`.
- [x] **10. Do zero e reinício**: `reset` e `local:provision` duas vezes (conferir se o volume do RDS sobra ou volta com a senha antiga), reinício do Floci com tudo no ECS e os smokes de novo.
- [x] **11. Documentação**: ADR 0029 e 0009, `infra/local` e `infra/terraform` (README e AGENTS), READMEs do `run`, do `run-worker` e do `activity-worker`, guia de ordem de implantação.
- [x] **12. Esteira local inteira e PR** (rule `local-ci-first`), merge por rebase e fechamento da issue.

## Validação

- `pnpm nx validate infra-local`, `terraform fmt` e `validate` dos envs alterados, `bash -n` e `shellcheck` dos scripts.
- `pnpm nx run infra-local:local:provision` do zero (`reset` antes), depois `run:smoke`, `run-worker:smoke`, `run-worker:smoke:activities` e `run:smoke:journey`.
- Parar a tarefa do servidor no ECS com uma execução aberta e conferir que ela continua depois da tarefa nova.
- Reiniciar o Floci com o servidor e os workers no ECS e rodar os smokes de novo (a corrida entre banco, servidor e workers).
- A esteira inteira da rule `local-ci-first` antes do PR.

## Critérios de aceite

- O servidor do Temporal roda no ECS do Floci, com o banco no RDS do Floci, e nada do Temporal fica no docker-compose.
- `pnpm nx run infra-local:local:provision` sobe tudo do zero (alcance em D11), e os smokes do `run`, do `run-worker` (inclusive `smoke:activities`) e do `run:smoke:journey` passam.
- Reiniciar a tarefa do servidor no ECS não perde execuções em andamento.
- O ADR 0029 e o `infra/local` descrevem o estado novo.

## Riscos e como voltar atrás

- **Memória** (14 GB na máquina): o servidor completo e o Postgres entram no lugar do `start-dev` (60 a 128 MiB, ADR 0029). A prova 0c mede antes de fixar CPU e memória da tarefa.
- **Reinício do Floci**: as tarefas são recriadas; o endereço estável (D1) e o banco persistente sustentam o critério.
- **Uma só prova do RDS** no repositório: a 0a confirma antes de construir.
- **Sem volta para os dados**: as execuções do SQLite não migram; os shards ficam fixos na criação do banco. O `DeleteDBInstance` deixou o volume do RDS nas provas: o passo 10 confere o que o `reset` faz com ele.
- **Voltar atrás**: o serviço `temporal` do compose volta pelo git (revert do PR), com um SQLite novo, e o `03-temporal.sh` volta a publicar o endereço.

## Decisões (todas tomadas: a D1 pelo mantenedor, as demais pelo caminho recomendado; o detalhe está no relatório)

| #   | Questão                                                                                                         | Recomendação feita antes da prova (a escolha final está no relatório)                                                                            |
| --- | --------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------ |
| D1  | Endereço estável do servidor                                                                                    | Cloud Map (`serviceRegistries`): a 0b passou; risco dos registros mortos de tarefas que caem (Floci 2.6.0)                                       |
| D2  | Quem publica `temporal/*` e em qual env do Terraform                                                            | Depois da D1; o `plan` do `services` exige o parâmetro antes                                                                                     |
| D3  | Alcance do RDS pelas tarefas e senha do banco                                                                   | Os dois caminhos passaram (proxy e endpoint na VPC); `secrets` com `valueFrom` do Secrets Manager chega à tarefa                                 |
| D4  | Schema, namespace e `workspaceId`                                                                               | Job do `admin-tools` (schema idempotente; namespace com describe antes do create), antes dos workers; a imagem exige o arquivo de dynamic config |
| D5  | Acesso do host (smokes, `promote`, `flociTest`, `%dev`)                                                         | Script único que roda o `admin-tools` na rede `process-platform-floci`                                                                           |
| D6  | Web UI (8233)                                                                                                   | Retirar e documentar: nenhum script nem guia a usa                                                                                               |
| D7  | Versão do servidor                                                                                              | 1.32.4, o mesmo minor de hoje                                                                                                                    |
| D8  | Ordem na partida do zero                                                                                        | Servidor, schema, namespace e atributo antes dos workers, no mesmo `local:provision`                                                             |
| D9  | Imagens do Temporal                                                                                             | Espelhadas no ECR do Floci, fixadas por `tag@digest`                                                                                             |
| D10 | Troca do servidor                                                                                               | `100/0` só para ele: nunca dois servidores contra o mesmo banco                                                                                  |
| D11 | Alcance de "sobe tudo do zero" (o `local:provision` hoje não constrói nem publica imagens nem roda o `promote`) | Ler o critério pelo guia de ordem de implantação: imagens publicadas antes, fora do `local:provision`                                            |

## Registro

- 20/12/2026: plano criado depois do levantamento e da decisão do mantenedor sobre o local do relatório; passo 0 à espera da aprovação.
- 20/12/2026, 12:39: plano e passo 0 aprovados pelo mantenedor; 12:51 a 13:40: passo 0 feito, com os smokes verdes no fim; decisões D1 a D5 e D11 em seguida, uma por vez.
- 20/12/2026, 18:57: PR #54 mesclado por rebase, com o CI verde de primeira; 19:16: subida do zero a partir da `main` verde (relatório, seção "Depois do merge").
