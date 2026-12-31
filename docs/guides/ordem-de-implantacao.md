# Guia: ordem de implantação

Em que ordem a infraestrutura e os serviços são criados, promovidos e destruídos, do Floci à produção. A decisão está no [ADR 0009](../adr/0009-camadas-e-ordem-de-implantacao.md); a divisão de donos, no [ADR 0004](../adr/0004-serverless-e-terraform.md); os destinos de runtime, no [ADR 0008](../adr/0008-adapters-de-runtime.md).

> **Estado atual.** Só existe o ambiente local: o Floci (`infra-local`), o deploy de serviços Serverless nele e o Terraform local (`infra-local-platform`, `infra-local-data`, `infra-local-temporal`, `infra-local-services` e `infra-local-backoffice`), os quatro primeiros encadeados pelo `local:provision` ([ADR 0011](../adr/0011-estrutura-profissional-do-terraform.md)) e o `infra-local-backoffice` aplicado depois dos deploys das APIs ([ADR 0050](../adr/0050-ambiente-de-desenvolvimento-inteiro-no-floci.md)). A borda do painel (`infra-local-edge`, L5) é opcional e vem por último. L0, os ambientes da AWS e o `contract:check` estão **a implementar**. As seções abaixo marcam o que é de hoje e o que é alvo.

## As camadas

| Camada             | Dono                                            | O que cria                                                                       | Existe hoje?                                                                                                                                                                                                                                                                                                     |
| ------------------ | ----------------------------------------------- | -------------------------------------------------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| **L0 bootstrap**   | Terraform                                       | Bucket e KMS do state, role OIDC do GitHub, budgets                              | A implementar                                                                                                                                                                                                                                                                                                    |
| **L1 platform**    | Terraform                                       | Rede, KMS, Cognito, ACM, Route 53, ECR, clusters ECS e EKS, ALB com listener 404 | Só local: rede, ECR, ALB com listener 404 e o listener HTTPS do painel na 3000, Cognito e clusters ECS e EKS (`infra-local-platform`).                                                                                                                                                                           |
| **L2 data**        | Terraform                                       | DynamoDB, RDS, buckets, SQS, SNS, EventBridge (com `prevent_destroy`)            | Só local: as tabelas do `access`, do `board` e do `integration`, os buckets dos anexos do `board` e dos estáticos do painel, as filas de entrada e de entregas do `integration` e o banco Postgres do Temporal no RDS (`infra-local-data`). O bootstrap do Floci ainda cria buckets, filas e tabelas de exemplo. |
| **L3 artefatos**   | Build do Nx                                     | Zip da Lambda, imagem OCI com a tag `sha-<commit>`                               | Parcial: zips de Lambda de Go e Java e as imagens OCI do `run-worker`, do `activity-worker` e do `backoffice-bff` e do `backoffice`, mais o espelho das imagens do Temporal e do Node do painel.                                                                                                                 |
| **L4 serviços**    | Serverless ou Terraform `services` e `temporal` | Funções, rotas, gatilhos, role do serviço, target group                          | Parcial: Lambdas com Serverless no Floci, containers em EC2, ECS ou EKS do Floci (`infra-local-services`) e o BFF em modo HTTP e o painel no ECS do Floci (`infra-local-backoffice`).                                                                                                                            |
| **L5 edge**        | Terraform                                       | CloudFront, domínios, mapeamentos de API, WAF                                    | Só local e opcional: o CloudFront na frente do painel compilado (`infra-local-edge`). Domínio próprio e WAF, a implementar.                                                                                                                                                                                      |
| **L6 verificação** | Nx e CI                                         | Smoke tests e `contract:check`                                                   | Parcial: smoke do ALB no Floci (`infra-local-services:smoke`); `contract:check` a implementar.                                                                                                                                                                                                                   |

O frontend Next é um serviço de L4 (Lambda `webApps` ou container). O CloudFront fica em L5 e os assets estáticos, em um bucket de L2. **Hoje o backoffice não tem deploy na AWS**: ele roda no ECS do Floci (env `backoffice`, L4, [ADR 0050](../adr/0050-ambiente-de-desenvolvimento-inteiro-no-floci.md)), em dois modos no mesmo endereço, um por vez. O de produção é a imagem compilada, a mesma de todo ambiente; o de desenvolvimento é o `next dev`, que monta o repositório do host e não é artefato de L3. O CI roda o e2e contra o servidor standalone do build, o mesmo da imagem.

### Recursos de L2 do `integration` (ADR 0048)

| Recurso                                                                                                                                                                      | Nome no Floci                                                                                         | Parâmetro SSM (`/process-platform/local/us-east-1/...`)                           |
| ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ----------------------------------------------------------------------------------------------------- | --------------------------------------------------------------------------------- |
| Tabela, com stream e TTL `expiresAt`; `gsi1` (entregas com tentativa pendente, esparso), `gsi2` (cliente do Cognito) e `gsi3` (outbox pendente, índice fixo da lib `outbox`) | `process-platform-local-integration`                                                                  | `integration/table/{name,arn,stream-arn}`                                         |
| Fila de entrada dos eventos assináveis (`card.created.v1`, `card.moved.v1`, `task.decided.v1` e `run.closed.v1`), com DLQ                                                    | `process-platform-local-integration-inbox` e `process-platform-local-integration-inbox-dlq`           | `integration/inbox-queue/{url,arn}` e `integration/inbox-dlq/{url,arn}`           |
| Fila das tentativas de entrega de webhook, com DLQ; sem policy, porque só o próprio serviço envia                                                                            | `process-platform-local-integration-deliveries` e `process-platform-local-integration-deliveries-dlq` | `integration/deliveries-queue/{url,arn}` e `integration/deliveries-dlq/{url,arn}` |
| Prefixo dos segredos de assinatura dos webhooks; o serviço cria os segredos em tempo de execução                                                                             | `process-platform/local/integration/webhooks/`                                                        | `integration/webhooks-secret-prefix/{name,arn}` (o `arn` é o curinga)             |

As regras do barramento de domínio que entregam na `integration-inbox` são as de `card.created.v1`, `card.moved.v1`, `task.decided.v1` e `run.closed.v1`. As duas últimas também entregam nas filas de entrada de `run`, `task` e `board`. Duas regras partem do próprio `integration`, pela outbox do `integration-consumer`, para a entrada externa: `card.create-requested.v1` entrega na `board-inbox` e `run.external-signal-requested.v1`, na `run-inbox`.

As mensagens da migração de execuções entre versões seguem a mesma ordem: os consumidores (`run`, `board` e `task`) são implantados antes do roteamento, e o roteamento antes do produtor. `run.migrate-requested.v1` e `card.run-swapped.v1` entregam na `run-inbox`; `card.run-swap-requested.v1` entrega na `board-inbox`; `run.migrated.v1` entrega na `task-inbox`. A `integration` fica de fora dessas mensagens. Quem lê a tabela do `run` (a API, o `run-consumer` e o `run-worker`) é implantado antes de quem grava o ciclo de vida `closed` com a causa `migrated` e o pedido pendente `MIGRATE`: o `RunTable` recusa valor desconhecido na leitura, então desfazer o escritor depois da primeira migração derruba a listagem do espaço, e o caminho de volta é voltar o leitor junto.

### Recursos de L2 do `assistance` (ADR 0065)

| Recurso                                                                                        | Nome no ambiente local                                                   |
| ---------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------ |
| Tabela, com TTL `expiresAt` e `gsi1` (registro de mudanças das sugestões, esparso), sem stream | `process-platform-local-assistance`                                      |
| Fila dos pedidos de sugestão, com DLQ; sem policy, porque só o próprio serviço envia           | `process-platform-local-assistance-suggestions`                          |
| Fila de entrada da exclusão do espaço (`workspace.deleted.v1`), com DLQ                        | `process-platform-local-assistance-inbox`                                |
| Segredos das chaves dos fornecedores, criados vazios; o mantenedor grava o valor               | `process-platform/local/assistance/openai-api-key` e `anthropic-api-key` |

O L1 cria o cliente de máquina do `assistance`, e o `infra-local-access` o aceita: a ordem é `platform`, `data` e `access`, antes do deploy do `assistance` e do `assistance-consumer`. O `assistance` lê do SSM os endereços do `process`, do `board`, do `run` e do `task` (os três últimos para explicar o caminho de um cartão): implante os quatro antes dele. O BFF lê `assistance/api/base-url` do SSM: implante o `assistance` antes dele.

## A ordem

```text
 criação:    L0 -> L1 -> L2 -> L3 -> L4 -> L5 -> L6
 destruição: L5 -> L4 -> L2 (à mão, protegida) -> L1 -> L0 (nunca)

 L3 não é destruída: artefatos são só construídos.
```

| Camada | Quando roda                                        | Criação | Destruição         |
| ------ | -------------------------------------------------- | ------- | ------------------ |
| L0     | Uma vez por ambiente, manual                       | 1ª      | Nunca              |
| L1     | Mudança de plataforma (rara)                       | 2ª      | Penúltima          |
| L2     | Rara                                               | 3ª      | Manual e protegida |
| L3     | Todo commit                                        | 4ª      | Não se aplica      |
| L4     | Todo release, por serviço                          | 5ª      | 2ª, depois do edge |
| L5     | Mudança de domínio ou de rota, e após o 1º serviço | 6ª      | 1ª                 |

Regras que valem sempre:

- A dependência aponta **só para baixo**, isto é, para camadas de número menor (L5 usa L4, nunca o contrário), e sempre pelo SSM canônico. Nada de `terraform_remote_state`.
- **Consulta entre serviços sim, operação só por mensagem** ([ADR 0024](../adr/0024-consulta-entre-servicos-e-operacoes-por-mensagem.md)). Se dois precisam do mesmo recurso, ele sobe para L2. Quem é consultado publica o endereço no SSM e é implantado antes de quem consulta, como o `access` antes do BFF (`pnpm nx docker:run access`, depois `pnpm nx deploy backoffice-bff`). O `integration` segue a mesma regra: o BFF lê o endereço da API dele pelo SSM nas rotas de webhooks, por isso ele é implantado antes do BFF, e consulta as permissões no `access`, por isso vem depois do `access`. As consultas não podem formar ciclo, senão não há ordem de implantação possível.
- **Quem lê um formato novo é implantado antes de quem o grava.** O leitor antigo recusa a propriedade que não conhece ou ignora a regra que ela traz. Na regra de exibição de um campo (`visibleWhen`, [ADR 0019](../adr/0019-dados-entre-etapas-e-expressoes-em-cel.md)), a ordem é: `task`, `task-consumer`, `run`, `run-worker` e `board`; depois o `process`, que passa a publicar o desenho com a regra; e por último o painel, que a escreve. Voltar atrás segue a ordem inversa, e o serviço que já leu um formulário com regra não volta à versão anterior enquanto houver tarefa ou execução com ela. O grupo de campos (`group`, [ADR 0041](../adr/0041-listas-laco-declarado-e-para-cada.md)) segue a mesma ordem, com o `run-consumer` junto do `task-consumer`: a versão anterior de um leitor recusa o tipo `group` e as linhas, e o `run-consumer` publica os eventos do `run` conferindo cada um contra o esquema que ele empacota. Com o esquema antigo, ele recusa o evento sem repetir, e a tarefa nunca nasce. O campo de arquivo (`file`, [ADR 0053](../adr/0053-arquivos-do-formulario-no-s3.md)) pede antes o bucket (`infra-local-data`), cujo nome o `task` lê do SSM no deploy; depois a mesma ordem do grupo, com o BFF, que leva as rotas do arquivo, entre o `process` e o painel. A conferência de campo por API (`check`, [ADR 0054](../adr/0054-conferencia-de-campo-por-api-externa.md)) pede antes o `infra-local-platform`, que cria os clientes de máquina do `task`, do `run` (o da conferência) e do `activity-worker`; depois a Lambda do `activity-worker`, cujo endereço o `task` e o `run` leem do SSM no deploy; e segue a ordem do arquivo. O grupo com texto longo, lista, arquivo, regra de exibição ou conferência num subcampo segue a mesma ordem, com o `activity-worker`, que atende o lote, antes do `task` e do `run`. A resolução de incidente por exceção não tem volta: depois do primeiro incidente resolvido assim, a versão anterior do `run` não lê o registro, e a correção é sempre para a frente. Nos quatro casos vale a mesma regra para voltar atrás.
- **Eventos do fluxo e de fim** ([ADR 0062](../adr/0062-eventos-intermediarios-e-de-fim.md)): `task-consumer` e `task`, que passam a retirar a tarefa pelo fim de término; `run-consumer` e `run`; `run-worker`, com o `promote`; `process`, que passa a publicar na semântica 6; e por último o painel. A execução de uma versão da semântica 6 não volta a um `run-worker` anterior.
- **Inícios por evento** ([ADR 0063](../adr/0063-inicio-por-evento-decisao-por-evento-e-dados-na-chamada.md)): `run-consumer`, `run` e `run-worker`, com o `promote`; as regras do barramento (`infra-local-data`), que levam `binding.activated.v1` e `binding.removed.v1` à `run-inbox` e `card.start-requested.v1` à `board-inbox`; `board-consumer` e `board`; `process`; e por último o painel. O `run` entra antes porque só a versão nova dele aceita o `run.start-requested.v1` com `trigger: event`, que o `board` novo publica. Para voltar atrás, remova primeiro os vínculos por evento: o `board` anterior não conhece o gatilho e os leria como vínculo de coluna.
- O `nx deploy` de um serviço **nunca** aplica infraestrutura como dependência. A ordem de `apply` é explícita no CI e no `local:provision`.

## Ambiente local (Floci)

**Hoje**, do zero, o fluxo é este:

```bash
pnpm nx run infra-local:reset                         # Floci vazio, com o bootstrap (bucket, fila, SSM)
pnpm nx run infra-local-platform:apply                # L1: rede, cluster, Cloud Map e os repositórios do ECR
pnpm nx docker:push-floci run-worker                  # L3: build e push (o push depende do build)
pnpm nx docker:push-floci activity-worker             # L3
pnpm nx run infra-local-temporal:images:push-floci    # L3: espelho das imagens oficiais do Temporal
pnpm nx run infra-local-data:apply                    # L2: as tabelas, as filas e o banco do Temporal, que os deploys leem
pnpm nx run infra-local-temporal:apply                # L4: o servidor do Temporal
pnpm nx run infra-local-temporal:smoke                # espera o namespace e o workspaceId
pnpm nx docker:run access                             # L4: o access no ECS, com a API que os outros serviços chamam
pnpm nx run infra-local-access:smoke                  # L6: espera as instâncias saudáveis
pnpm nx deploy process                                # consulta o access; o run-worker lê process/api/base-url
pnpm nx run infra-local:local:provision               # reaplica L1, L2, o Temporal e o access sem mudança e sobe os workers (L4) e o smoke (L6)
pnpm nx promote run-worker                            # versão corrente do worker no Temporal
pnpm nx deploy access-consumer                        # lê o stream da tabela do access (L2) e publica a outbox
pnpm nx deploy activity-worker                        # a conferência de campo por API: consulta o process e o access
pnpm nx deploy task                                   # consulta o access e o activity-worker
pnpm nx deploy board                                  # consulta o access, o process e o task
pnpm nx deploy board-consumer                         # lê o stream da tabela do board (L2)
pnpm nx deploy run                                    # consulta o access, o process e o activity-worker
pnpm nx deploy run-consumer                           # lê o stream da tabela do run (L2)
pnpm nx deploy task-consumer                          # lê o stream da tabela do task (L2)
pnpm nx deploy integration                            # consulta o access
pnpm nx deploy integration-consumer                   # lê o stream da tabela do integration (L2)
pnpm nx deploy assistance-consumer                    # responde os pedidos da operação assistida; consulta o access
pnpm nx deploy assistance                             # consulta o access, o process, o board, o run e o task
pnpm nx deploy backoffice-bff                         # lê o SSM de todos os serviços: por último
pnpm nx dev backoffice                                # L4: o BFF em modo HTTP e o painel em next dev no ECS do Floci; publica as imagens antes e confere no fim
pnpm nx docker:run backoffice                         # ou o painel compilado, no mesmo endereço; troca a versão no ar sem derrubar pedido
pnpm nx run infra-local-edge:apply                    # L5, opcional: o CloudFront na frente do painel compilado
pnpm nx run infra-local-edge:smoke                    # L6: confere a borda e a recusa do acesso direto
```

Com o ambiente de pé, uma mudança só repete o passo que ela toca: o `local:provision` reaplica tudo sem efeito no que não mudou.

O `access` roda em container no `infra-local-access`, que cria a API privada dele e publica `access/api/base-url` e `access/api/id` ([ADR 0066](../adr/0066-access-no-ecs.md)). A versão nova e a volta estão no [runbook](../runbooks/access-no-ecs.md). Quem implanta um serviço que consulta o `access` antes desse env recebe o erro do parâmetro que falta.

O `infra-local-backoffice` vem depois dos deploys das APIs porque lê o `<serviço>/api/base-url` de cada uma (`access`, `board`, `process`, `run`, `task` e `integration`), e por isso o `local:provision` não o cobre: o `plan` falha listando o que falta no SSM. Ele sobe o BFF em modo HTTP (a imagem `backoffice-bff`, o mesmo binário da Lambda, atrás do ALB nas rotas `/auth/*`, `/access/*` e `/panel-api/*`) e o painel, no modo que está registrado no SSM (`backoffice/panel-release/mode`): o de desenvolvimento usa a imagem do Node, espelhada no ECR do Floci, com o repositório do host montado, e o de produção, a imagem `backoffice`. O `apply` publica antes a imagem do BFF e o espelho do Node (L3: `docker:push-floci` e `images:push-floci`); a do painel é publicada pelo `docker:run backoffice`, e a versão anterior volta por `pnpm nx docker:rollback backoffice`. A origem do painel é `https://localhost:3000`, o listener HTTPS do ALB (L1) que o compose publica no host; o `local:destroy` começa por este env, e a Lambda do BFF segue sendo o destino na AWS. Detalhes e o fluxo de uso: [setup local](../onboarding/setup-local.md).

O servidor do Temporal sobe no L4 antes dos workers, no `infra-local-temporal`, que publica o endereço que o `infra-local-services` lê ([ADR 0029](../adr/0029-motor-de-execucao-temporal-auto-hospedado.md)); as imagens dele são as oficiais, espelhadas no ECR do Floci com a tag de origem e o começo do digest. Os workers de container (`run-worker` e `activity-worker`) sobem no L4 com uma tag só, a de `tools/container/image-tag.sh`, que muda com o conteúdo de `apps/backend` e `packages`: o `apply` do `infra-local-services` publica antes as duas imagens (`docker:push-floci` de cada worker), e o `pnpm nx docker:run <worker>` é o push desse worker seguido desse `apply`; exporte a mesma `IMAGE_TAG` em todo passo que rodar à parte, e marque a versão do `run-worker` com `pnpm nx promote run-worker` ([guia de imagens](./imagens-de-container.md)). O `run-worker` consome o `workspace.deleted.v1` que o `access-consumer` publica: implante o worker antes do `access-consumer`, para nenhum evento ir à DLQ da `run-inbox` por falta de rota.

O `docker:run` do painel publica os arquivos estáticos em volta da troca de versão. Antes dela, envia ao bucket do `data` o que falta; depois do smoke, aposenta o que não é da versão no ar, que o S3 apaga em 30 dias. O `docker:rollback` faz o mesmo com a versão anterior. Repetir a publicação não envia nada. Se a borda estiver no ar, ele limpa o cache só dos arquivos de nome fixo que mudaram. Cada passo escreve uma linha em JSON com o que enviou, manteve e aposentou.

O `infra-local-edge` é o último: lê no SSM o que as outras camadas publicaram e não altera nenhuma. O `destroy` dele devolve o endereço direto do painel. Na AWS, a mesma ordem vale, com o HTTPS até a origem e o domínio próprio.

**Alvo** (a implementar): o bucket de uploads e a fila `sample-events` saírem do bootstrap de `infra/local` para o Terraform.

Tudo roda no Floci, **inclusive a implantação do frontend** como se fosse na AWS. Os destinos de container também têm emulação, segundo a documentação do Floci (veja o [overview de arquitetura](../architecture/overview.md#destinos-de-deploy)).

## Promoção entre ambientes

```text
 local (Floci) --merge na main--> dev --tag de RC--> homolog --tag de release--> prod
                (automático)             (por tag)                (com aprovação
                                                                   no environment
                                                                   do GitHub)
```

- O artefato promovido é o **mesmo**: a imagem com a tag `sha-<commit>`, ou o zip, construído em L3. Por ambiente rodam só o `plan` e o `apply`.
- No Floci a ordem é a mesma de `dev` e `prod`.
- **Gate entre fases**: cada fase confere os parâmetros SSM de que precisa e falha cedo, listando o que falta, em vez de falhar no meio do `apply`.

## Ciclos que a ordem evita

| Ciclo                                 | Como se evita                                                                       |
| ------------------------------------- | ----------------------------------------------------------------------------------- |
| CloudFront precisa da URL da API      | A API publica a URL no SSM e o edge (L5) roda depois dos serviços (L4).             |
| CORS precisa do domínio do CloudFront | Use o domínio customizado, conhecido em L1, nunca o gerado pelo CloudFront.         |
| Permissão em recurso compartilhado    | Dê a permissão na role do serviço (identity-based), e não em resource policy de L2. |
| Prioridade de regra no ALB            | Cada serviço tem uma faixa reservada, em um registro versionado.                    |
| Imagem construída em L3               | ECS e EKS recebem o tag como variável: `image_tag=sha-<commit>`.                    |

## Projetos Nx

Hoje existem `infra-local-platform` (L1), `infra-local-data` (L2), `infra-local-temporal` (L4, o servidor do Temporal), `infra-local-services` (L4) e `infra-local-backoffice` (L4, o BFF em modo HTTP e o painel), com `plan`, `apply` e `destroy` sem cache e `fmt`, `validate` e `lint` com cache ([`infra/terraform`](../../infra/terraform/README.md)). Previstos, a implementar:

| Projeto                   | Camada         | Targets         |
| ------------------------- | -------------- | --------------- |
| `infra-<stage>-bootstrap` | L0             | `plan`, `apply` |
| `infra-<stage>-platform`  | L1             | `plan`, `apply` |
| `infra-<stage>-data`      | L2             | `plan`, `apply` |
| `infra-<stage>-temporal`  | L4 (container) | `plan`, `apply` |
| `infra-<stage>-services`  | L4 (container) | `plan`, `apply` |
| `infra-<stage>-edge`      | L5             | `plan`, `apply` |

`plan` e `apply` **não usam cache**. As `implicitDependencies` entre projetos (L2 para L1, L4 para L2, L5 para L4) existem só para o grafo e para o `nx affected`: dizem o que foi afetado, e não o que aplicar primeiro.

## Acrescentar um serviço

1. **Decida o dono de cada recurso** com a [regra do ADR 0004](../adr/0004-serverless-e-terraform.md): se o dado sobrevive ao código, ou se mais de um serviço usa, é do Terraform.
2. **Escolha o destino**: Lambda (Serverless) ou container (módulo Terraform), conforme o [ADR 0008](../adr/0008-adapters-de-runtime.md).
3. **Leia o que precisa pelo SSM**, em `/process-platform/<stage>/<região>/...`, e nunca pelo state de outra camada.
4. **Publique o que outros precisam** (URL da API, ARNs) como parâmetro SSM; o edge e o `contract:check` dependem disso.
5. **Em container**, reserve uma faixa de prioridades de regra no ALB, no registro versionado.
6. **Não crie recurso de L1 ou L2** no serviço, nem dependa de outro serviço.
