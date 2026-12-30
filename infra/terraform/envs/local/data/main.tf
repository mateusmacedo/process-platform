locals {
  name = "process-platform-local"

  # NOTE: prefixo dos segredos das conexões do process (ADR 0044). O process os
  # cria, troca e apaga no Secrets Manager, e o activity-worker só os lê; os
  # dois alcançam só segredos com este prefixo, pelo ARN curinga do contrato.
  connections_secret_prefix = "process-platform/local/process/connections/"

  # NOTE: prefixo dos segredos de assinatura dos webhooks do integration (ADR
  # 0048). O serviço os cria, troca e apaga no Secrets Manager em tempo de
  # execução; o ARN curinga deste prefixo vai ao SSM, como o das conexões.
  webhooks_secret_prefix = "process-platform/local/integration/webhooks/"

  # NOTE: o registro de mudanças do workspace (ADR 0045), o mesmo nas tabelas
  # do board, do run e do task: a lib outbox grava as chaves em todo item da
  # outbox, com o mesmo nome nas três (como o `gsi3`), e por isso o board pula
  # o `gsi4`. O índice projeta só o que a rota `changes` lê; o `eventId` sai da
  # chave de ordenação, e o `expiresAt` deixa a leitura pular o item vencido
  # que o TTL ainda não apagou.
  changes_index = {
    name            = "gsi5"
    hash_key        = "gsi5pk"
    range_key       = "gsi5sk"
    projection_type = "INCLUDE"
    non_key_attributes = [
      "type",
      "aggregateId",
      "aggregateVersion",
      "occurredAt",
      "expiresAt",
      "resourceType",
      "scopeBoardId",
      "scopeCardId",
      "scopeRunId",
      "scopeTaskId",
    ]
  }

  # WHY: o registro de mudanças das sugestões só copia o que a rota de mudanças
  # decide: a pessoa, a intenção e a revisão. O identificador vem na chave, e o
  # pedido, as partes e o texto da pessoa ficam só na tabela.
  assistance_changes_index = {
    name               = "gsi1"
    hash_key           = "gsi1pk"
    range_key          = "gsi1sk"
    projection_type    = "INCLUDE"
    non_key_attributes = ["personId", "intent", "revision"]
  }

  # NOTE: a visibilidade é 6 vezes o timeout de 150 s da função das sugestões
  # (`apps/backend/AGENTS.md`); o consumidor a encurta por mensagem enquanto
  # trabalha. A retenção é curta porque a sugestão vale 1 hora.
  assistance_suggestions_visibility_timeout_seconds = 900
  assistance_suggestions_retention_seconds          = 86400

  # NOTE: os segredos das chaves dos fornecedores (ADR 0065). O Terraform cria só
  # o segredo, sem versão: quem grava o valor é o mantenedor.
  assistance_provider_secrets = {
    openai    = "process-platform/local/assistance/openai-api-key"
    anthropic = "process-platform/local/assistance/anthropic-api-key"
  }

  tags = {
    app        = "process-platform"
    stage      = "local"
    layer      = "data"
    managed-by = "terraform"
  }
}

# Dados do serviço access (ADR 0021): pessoas, vínculos com o provedor de
# identidade, workspaces, membros e papéis, numa tabela só, com a outbox do
# evento de exclusão do workspace (ADR 0046). O índice `gsi1` lista todos os
# workspaces e os workspaces de cada pessoa, e o `gsi3`, a outbox pendente. O
# stream alimenta o publicador da outbox (`access-consumer`), e o TTL limpa a
# outbox (ADR 0032). Sem o `gsi5`: ninguém lê o registro de mudanças do access.
#
# NOTE: o Floci é descartável; o destroy local precisa levar a tabela junto, por
# isso a proteção contra exclusão fica desligada aqui e nas tabelas abaixo. O
# PITR também: no Floci, o diário dele só cresce e deixa toda escrita mais lenta,
# até a transação passar do prazo dos serviços.
module "access_table" {
  source = "../../../modules/dynamodb-table"

  name                   = "${local.name}-access"
  deletion_protection    = false
  point_in_time_recovery = false
  stream_view_type       = "NEW_AND_OLD_IMAGES"
  ttl_attribute          = "expiresAt"
  global_secondary_indexes = [
    { name = "gsi1", hash_key = "gsi1pk", range_key = "gsi1sk" },
    { name = "gsi3", hash_key = "gsi3pk", range_key = "gsi3sk" },
  ]
}

# NOTE: dados do serviço board (ADR 0030): quadros, colunas, cartões, idempotência
# e outbox numa tabela só, desenhada no README do serviço (seção "Dados"). O
# `gsi1` lista os cartões de uma coluna por posição, o `gsi2`, os quadros do
# workspace, o `gsi3`, a outbox pendente (ADR 0040), o `gsi5`, o registro de
# mudanças do workspace (ADR 0045), e o `gsi6`, o próximo disparo das agendas
# das automações ligadas (ADR 0047; esparso, só as agendas o têm). O stream
# alimenta o publicador da outbox, e o TTL limpa a idempotência e a outbox
# (ADR 0032).
module "board_table" {
  source = "../../../modules/dynamodb-table"

  name                   = "${local.name}-board"
  deletion_protection    = false
  point_in_time_recovery = false
  stream_view_type       = "NEW_AND_OLD_IMAGES"
  ttl_attribute          = "expiresAt"
  global_secondary_indexes = [
    { name = "gsi1", hash_key = "gsi1pk", range_key = "gsi1sk" },
    { name = "gsi2", hash_key = "gsi2pk", range_key = "gsi2sk" },
    { name = "gsi3", hash_key = "gsi3pk", range_key = "gsi3sk" },
    { name = "gsi6", hash_key = "gsi6pk", range_key = "gsi6sk" },
    local.changes_index,
  ]
}

# NOTE: conteúdo dos anexos dos cartões do board (ADR 0036). O serviço grava e
# lê os arquivos; o painel nunca fala com o bucket. O Floci é descartável, e o
# destroy local leva os objetos junto.
module "board_attachments" {
  source = "../../../modules/s3-bucket"

  name          = "${local.name}-board-attachments"
  force_destroy = true
}

# NOTE: arquivos dos campos do formulário, guardados pelo task (ADR 0053). O
# envio nasce com a etiqueta `status=pending`, e a decisão da tarefa a troca nos
# arquivos usados; o que continua pendente expira. O prazo é maior que o do
# registro do envio na tabela (7 dias), para o objeto nunca sair antes dele.
module "task_files" {
  source = "../../../modules/s3-bucket"

  name          = "${local.name}-task-files"
  force_destroy = true
  expiring_tag  = { key = "status", value = "pending", days = 8 }
}

# NOTE: os arquivos que o navegador pede do painel compilado (`_next/static` e
# `public`), enviados na publicação (docker:run do painel) e lidos só pela borda
# (ADR 0009). O arquivo que sai da versão no ar ganha a etiqueta e fica pelo
# prazo, para a aba aberta na versão antiga ainda achar o que pede.
module "backoffice_static" {
  source = "../../../modules/s3-bucket"

  name                  = "${local.name}-backoffice-static"
  force_destroy         = true
  cloudfront_account_id = data.aws_caller_identity.current.account_id
  expiring_tag          = { key = "retired", value = "true", days = 30 }
}

# NOTE: dados do serviço process (ADR 0030 e ADR 0039): definições, ponteiro e
# histórico do rascunho, versões publicadas e idempotência numa tabela só,
# desenhada no README do serviço (seção "Dados"). O `gsi1` lista as definições do
# workspace, e o TTL limpa a idempotência (ADR 0032).
module "process_table" {
  source = "../../../modules/dynamodb-table"

  name                   = "${local.name}-process"
  deletion_protection    = false
  point_in_time_recovery = false
  ttl_attribute          = "expiresAt"
  global_secondary_indexes = [
    { name = "gsi1", hash_key = "gsi1pk", range_key = "gsi1sk" },
  ]
}

# NOTE: dados do serviço run (ADR 0030 e ADR 0040): a projeção da execução, a
# idempotência e a outbox numa tabela só. O `gsi1` lista as execuções do
# workspace por estado, o `gsi2`, as execuções do cartão, o `gsi3`, a outbox
# pendente, o `gsi4`, os incidentes abertos do workspace (ADR 0043), as
# migrações em aberto e as mensagens guardadas pelo vencimento (ADR 0057), e o
# `gsi5`, o registro de mudanças do workspace (ADR 0045). O stream alimenta o
# publicador da outbox, e o TTL limpa a idempotência, a outbox (ADR 0032) e a
# mensagem guardada que a rodada do vencimento não apagou.
module "run_table" {
  source = "../../../modules/dynamodb-table"

  name                   = "${local.name}-run"
  deletion_protection    = false
  point_in_time_recovery = false
  stream_view_type       = "NEW_AND_OLD_IMAGES"
  ttl_attribute          = "expiresAt"
  global_secondary_indexes = [
    { name = "gsi1", hash_key = "gsi1pk", range_key = "gsi1sk" },
    { name = "gsi2", hash_key = "gsi2pk", range_key = "gsi2sk" },
    { name = "gsi3", hash_key = "gsi3pk", range_key = "gsi3sk" },
    { name = "gsi4", hash_key = "gsi4pk", range_key = "gsi4sk" },
    local.changes_index,
  ]
}

# NOTE: dados do serviço task (ADR 0030 e ADR 0040): as tarefas humanas, a
# idempotência e a outbox numa tabela só. O `gsi1` lista as tarefas do workspace
# por estado, o `gsi2`, as tarefas do quadro por estado, o `gsi3`, a outbox
# pendente, o `gsi4`, as tarefas de cada candidato (pessoa, papel, grupo,
# cargo ou unidade do workspace, ou qualquer membro) por estado, para a caixa
# de quem chama: a tarefa com vários candidatos tem um item a mais por
# candidato além do primeiro (ADR 0058). O `gsi5` é o registro de mudanças do
# workspace (ADR 0045). O stream alimenta o publicador da outbox, e o TTL limpa
# a idempotência e a outbox (ADR 0032).
module "task_table" {
  source = "../../../modules/dynamodb-table"

  name                   = "${local.name}-task"
  deletion_protection    = false
  point_in_time_recovery = false
  stream_view_type       = "NEW_AND_OLD_IMAGES"
  ttl_attribute          = "expiresAt"
  global_secondary_indexes = [
    { name = "gsi1", hash_key = "gsi1pk", range_key = "gsi1sk" },
    { name = "gsi2", hash_key = "gsi2pk", range_key = "gsi2sk" },
    { name = "gsi3", hash_key = "gsi3pk", range_key = "gsi3sk" },
    { name = "gsi4", hash_key = "gsi4pk", range_key = "gsi4sk" },
    local.changes_index,
  ]
}

# NOTE: dados do serviço integration (ADR 0048): inscrições de webhook, entradas
# externas, tentativas de entrega, idempotência e outbox numa tabela só. O `gsi1`
# lista as entregas com nova tentativa agendada (esparso: só o item de entrega
# com tentativa pendente leva a chave), o `gsi2` acha a integração de entrada
# pelo client do Cognito, e o `gsi3`, a outbox pendente, é o índice fixo da lib
# `outbox`. O stream alimenta o publicador da outbox, e o TTL limpa a
# idempotência e a outbox (ADR 0032).
module "integration_table" {
  source = "../../../modules/dynamodb-table"

  name                   = "${local.name}-integration"
  deletion_protection    = false
  point_in_time_recovery = false
  stream_view_type       = "NEW_AND_OLD_IMAGES"
  ttl_attribute          = "expiresAt"
  global_secondary_indexes = [
    { name = "gsi1", hash_key = "gsi1pk", range_key = "gsi1sk" },
    { name = "gsi2", hash_key = "gsi2pk", range_key = "gsi2sk" },
    { name = "gsi3", hash_key = "gsi3pk", range_key = "gsi3sk" },
  ]
}

# NOTE: tabela própria do activity-worker (ADR 0044): o registro de efeito de
# cada atividade (EFFECT#<chave>) e as vagas por conexão (CONN#<workspace>#<conexão>),
# com escrita condicional, nas chaves PK e SK do desenho; o TTL limpa os
# efeitos antigos e as vagas de conexões apagadas.
module "activity_worker_table" {
  source = "../../../modules/dynamodb-table"

  name                   = "${local.name}-activity-worker"
  hash_key               = "PK"
  range_key              = "SK"
  deletion_protection    = false
  point_in_time_recovery = false
  ttl_attribute          = "expiresAt"
}

# NOTE: o grafo de cada revisão do rascunho do process, um objeto imutável por
# revisão (ADR 0039). O painel nunca fala com o bucket. O Floci é descartável, e
# o destroy local leva os objetos junto.
module "process_drafts" {
  source = "../../../modules/s3-bucket"

  name          = "${local.name}-process-drafts"
  force_destroy = true
}

# WHY: o catálogo de mensagens dos ADRs 0040 e 0048 num lugar só: cada tipo e as
# filas de entrada que o recebem. A regra do barramento e a policy de cada fila saem
# daqui, então uma mensagem nova entra numa linha. O tempo de visibilidade é 6
# vezes o timeout de 60 s do `board-consumer`, a convenção de fila de
# `apps/backend/AGENTS.md`.
# NOTE: as filas de entrada são módulos separados, e não um `for_each`: a regra do
# barramento aponta para a fila, e a policy da fila aponta para a regra, e só a
# referência a cada módulo pela saída evita o ciclo no grafo do Terraform.
# NOTE: a visibilidade das filas consumidas por Lambda é 6 vezes o timeout da
# função (60 s); a da run-inbox, lida pelo worker em container com prazo de
# 30 s por mensagem, é o dobro desse prazo, para reentregar logo depois de uma
# queda do worker.
locals {
  inbox_visibility_timeout_seconds     = 360
  run_inbox_visibility_timeout_seconds = 60
  inbox_services                       = ["run", "task", "board", "integration", "assistance"]

  message_destinations = {
    "binding.activated.v1"                    = ["run"]
    "binding.removed.v1"                      = ["run"]
    "run.start-requested.v1"                  = ["run"]
    "run.cancel-requested.v1"                 = ["run"]
    "run.pause-requested.v1"                  = ["run"]
    "run.resume-requested.v1"                 = ["run"]
    "run.signal-requested.v1"                 = ["run"]
    "run.external-signal-requested.v1"        = ["run"]
    "run.signal-thrown.v1"                    = ["run"]
    "run.signal-publication-requested.v1"     = ["run"]
    "run.message-requested.v1"                = ["run"]
    "run.message-sent.v1"                     = ["run", "integration"]
    "run.message-publication-requested.v1"    = ["run"]
    "run.incident-resolution-requested.v1"    = ["run"]
    "run.ad-hoc-activity-requested.v1"        = ["run"]
    "run.ad-hoc-activity-cancel-requested.v1" = ["run"]
    "run.migrate-requested.v1"                = ["run"]
    "run.analysis-requested.v1"               = ["run"]
    "card.milestone-applied.v1"               = ["run"]
    "card.capacity-wait-expired.v1"           = ["run"]
    "card.run-swapped.v1"                     = ["run"]
    "task.decided.v1"                         = ["run", "board", "integration"]
    "task.completion-requested.v1"            = ["task"]
    "task.dispatched.v1"                      = ["task"]
    "run.decision-rejected.v1"                = ["task"]
    "task.withdrawn.v1"                       = ["task"]
    "run.paused.v1"                           = ["task"]
    "run.resumed.v1"                          = ["task"]
    "run.closed.v1"                           = ["task", "board", "integration"]
    "run.migrated.v1"                         = ["task"]
    "card.milestone-requested.v1"             = ["board"]
    "card.run-swap-requested.v1"              = ["board"]
    "card.create-requested.v1"                = ["board"]
    "card.start-requested.v1"                 = ["board"]
    "card.created.v1"                         = ["integration"]
    "card.moved.v1"                           = ["integration"]
    "workspace.deleted.v1"                    = ["run", "board", "integration", "assistance"]
  }

  inbox_queue_arns = {
    run         = module.run_inbox.arn
    task        = module.task_inbox.arn
    board       = module.board_inbox.arn
    integration = module.integration_inbox.arn
    assistance  = module.assistance_inbox.arn
  }

  inbox_rule_arns = {
    for service in local.inbox_services : service => [
      for detail_type, services in local.message_destinations :
      module.domain_bus.rule_arns[detail_type] if contains(services, service)
    ]
  }
}

# NOTE: fila de entrada da aplicação do run, com a DLQ (ADR 0040). A policy
# libera o envio só das regras do barramento que apontam para ela.
module "run_inbox" {
  source = "../../../modules/sqs-queue"

  name                       = "${local.name}-run-inbox"
  visibility_timeout_seconds = local.run_inbox_visibility_timeout_seconds
  allowed_event_rule_arns    = local.inbox_rule_arns["run"]
}

# NOTE: fila de entrada da aplicação do task, com a DLQ (ADR 0040). A policy
# libera o envio só das regras do barramento que apontam para ela.
module "task_inbox" {
  source = "../../../modules/sqs-queue"

  name                       = "${local.name}-task-inbox"
  visibility_timeout_seconds = local.inbox_visibility_timeout_seconds
  allowed_event_rule_arns    = local.inbox_rule_arns["task"]
}

# NOTE: fila de entrada da aplicação do board, com a DLQ (ADR 0040). A policy
# libera o envio só das regras do barramento que apontam para ela.
module "board_inbox" {
  source = "../../../modules/sqs-queue"

  name                       = "${local.name}-board-inbox"
  visibility_timeout_seconds = local.inbox_visibility_timeout_seconds
  allowed_event_rule_arns    = local.inbox_rule_arns["board"]
}

# NOTE: fila de entrada da aplicação do integration, com a DLQ (ADR 0048). Recebe
# os eventos assináveis do barramento, e a policy libera o envio só das regras
# que apontam para ela.
module "integration_inbox" {
  source = "../../../modules/sqs-queue"

  name                       = "${local.name}-integration-inbox"
  visibility_timeout_seconds = local.inbox_visibility_timeout_seconds
  allowed_event_rule_arns    = local.inbox_rule_arns["integration"]
}

# NOTE: fila das tentativas de entrega de webhook do integration, com a DLQ (ADR
# 0048). Quem envia é o próprio serviço (o publicador e a varredura), e não o
# barramento: nenhuma regra aponta para ela, então a fila não tem policy, e o
# envio sai da role do serviço (ADR 0009).
module "integration_deliveries" {
  source = "../../../modules/sqs-queue"

  name                       = "${local.name}-integration-deliveries"
  visibility_timeout_seconds = local.inbox_visibility_timeout_seconds
}

# NOTE: dados do serviço assistance (ADR 0065): configuração, gasto do mês,
# sugestões, partes, chamadas e pedidos abertos numa tabela só. O `gsi1` é o
# registro de mudanças, esparso, que o canal de avisos lê, e o TTL apaga o que
# venceu. Sem stream: o pedido vai direto à fila, e não há outbox.
module "assistance_table" {
  source = "../../../modules/dynamodb-table"

  name                     = "${local.name}-assistance"
  deletion_protection      = false
  point_in_time_recovery   = false
  ttl_attribute            = "expiresAt"
  global_secondary_indexes = [local.assistance_changes_index]
}

# NOTE: fila dos pedidos de sugestão, com a DLQ. Quem envia é o próprio serviço,
# e não o barramento: sem policy, o envio sai da role da função (ADR 0009).
module "assistance_suggestions" {
  source = "../../../modules/sqs-queue"

  name                       = "${local.name}-assistance-suggestions"
  visibility_timeout_seconds = local.assistance_suggestions_visibility_timeout_seconds
  message_retention_seconds  = local.assistance_suggestions_retention_seconds
}

# NOTE: fila de entrada da aplicação do assistance, com a DLQ (ADR 0040). A
# policy libera o envio só das regras do barramento que apontam para ela.
module "assistance_inbox" {
  source = "../../../modules/sqs-queue"

  name                       = "${local.name}-assistance-inbox"
  visibility_timeout_seconds = local.inbox_visibility_timeout_seconds
  allowed_event_rule_arns    = local.inbox_rule_arns["assistance"]
}

resource "aws_secretsmanager_secret" "assistance_provider_key" {
  for_each = local.assistance_provider_secrets

  name                    = each.value
  description             = "${each.key} API key used by the assistance consumer, filled by hand"
  recovery_window_in_days = 0
}

# NOTE: o barramento de domínio (ADR 0040), com uma regra por tipo de mensagem,
# entregando nas filas de entrada de `local.message_destinations`.
module "domain_bus" {
  source = "../../../modules/event-bus"

  name = "${local.name}-domain"
  rules = {
    for detail_type, services in local.message_destinations : detail_type => {
      targets = { for service in services : "${service}-inbox" => local.inbox_queue_arns[service] }
    }
  }
}

# NOTE: a fundação de rede vem do contrato da plataforma (L1), a dependência
# para baixo do ADR 0009. O contrato só tem String com identificadores, por isso
# a leitura é o `insecure_value`, que não marca o valor como sensível.
data "aws_ssm_parameter" "platform" {
  for_each = toset([
    "platform/vpc/id",
    "platform/public-subnets/ids",
    "platform/temporal-security-group/id",
  ])

  name = "/process-platform/local/${var.region}/${each.key}"
}

# Banco do servidor do Temporal (ADR 0029): o servidor cria nele os bancos
# `temporal` e `temporal_visibility` ao partir, e só o security group dele, do
# L1, alcança a porta. No Floci, o endereço é o do RDS
# na VPC (`FLOCI_SERVICES_RDS_ENDPOINTS_IN_VPC` no compose), alcançado pelas
# tarefas ECS nas subnets da plataforma.
#
# NOTE: o Floci é descartável; a proteção contra exclusão fica desligada, como a
# das tabelas, para o destroy local levar o banco junto. O
# sg_reference_account_id é o contorno do Floci 2.6.0 da regra do security
# group, o mesmo do módulo network.
module "temporal_database" {
  source = "../../../modules/rds-postgres"

  name                       = "${local.name}-temporal"
  vpc_id                     = data.aws_ssm_parameter.platform["platform/vpc/id"].insecure_value
  subnet_ids                 = split(",", data.aws_ssm_parameter.platform["platform/public-subnets/ids"].insecure_value)
  allowed_security_group_ids = [data.aws_ssm_parameter.platform["platform/temporal-security-group/id"].insecure_value]
  username                   = "temporal"
  backup_retention_days      = 0
  deletion_protection        = false
  sg_reference_account_id    = "000000000000"
}

data "aws_caller_identity" "current" {}

data "aws_partition" "current" {}

# NOTE: o contrato da camada de dados (L2); os serviços leem só daqui (ADR 0004).
module "contract" {
  source = "../../../modules/ssm-contract"

  stage  = "local"
  region = var.region
  layer  = "L2"

  parameters = {
    "access/table/name"                       = module.access_table.name
    "access/table/arn"                        = module.access_table.arn
    "access/table/stream-arn"                 = module.access_table.stream_arn
    "board/table/name"                        = module.board_table.name
    "board/table/arn"                         = module.board_table.arn
    "board/table/stream-arn"                  = module.board_table.stream_arn
    "board/attachments-bucket/name"           = module.board_attachments.name
    "board/attachments-bucket/arn"            = module.board_attachments.arn
    "process/table/name"                      = module.process_table.name
    "process/table/arn"                       = module.process_table.arn
    "run/table/name"                          = module.run_table.name
    "run/table/arn"                           = module.run_table.arn
    "run/table/stream-arn"                    = module.run_table.stream_arn
    "run/table/index-arn"                     = "${module.run_table.arn}/index/*"
    "task/table/name"                         = module.task_table.name
    "task/table/arn"                          = module.task_table.arn
    "task/table/stream-arn"                   = module.task_table.stream_arn
    "backoffice/static-bucket/name"           = module.backoffice_static.name
    "backoffice/static-bucket/arn"            = module.backoffice_static.arn
    "backoffice/static-bucket/domain-name"    = module.backoffice_static.regional_domain_name
    "task/files-bucket/name"                  = module.task_files.name
    "task/files-bucket/arn"                   = module.task_files.arn
    "events/domain-bus/name"                  = module.domain_bus.name
    "events/domain-bus/arn"                   = module.domain_bus.arn
    "run/inbox-queue/url"                     = module.run_inbox.url
    "run/inbox-queue/arn"                     = module.run_inbox.arn
    "run/inbox-dlq/url"                       = module.run_inbox.dlq_url
    "run/inbox-dlq/arn"                       = module.run_inbox.dlq_arn
    "task/inbox-queue/url"                    = module.task_inbox.url
    "task/inbox-queue/arn"                    = module.task_inbox.arn
    "task/inbox-dlq/url"                      = module.task_inbox.dlq_url
    "task/inbox-dlq/arn"                      = module.task_inbox.dlq_arn
    "board/inbox-queue/url"                   = module.board_inbox.url
    "board/inbox-queue/arn"                   = module.board_inbox.arn
    "board/inbox-dlq/url"                     = module.board_inbox.dlq_url
    "board/inbox-dlq/arn"                     = module.board_inbox.dlq_arn
    "process/drafts-bucket/name"              = module.process_drafts.name
    "process/drafts-bucket/arn"               = module.process_drafts.arn
    "process/connections-secret-prefix/name"  = local.connections_secret_prefix
    "process/connections-secret-prefix/arn"   = "arn:${data.aws_partition.current.partition}:secretsmanager:${var.region}:${data.aws_caller_identity.current.account_id}:secret:${local.connections_secret_prefix}*"
    "activity-worker/table/name"              = module.activity_worker_table.name
    "activity-worker/table/arn"               = module.activity_worker_table.arn
    "integration/table/name"                  = module.integration_table.name
    "integration/table/arn"                   = module.integration_table.arn
    "integration/table/stream-arn"            = module.integration_table.stream_arn
    "integration/inbox-queue/url"             = module.integration_inbox.url
    "integration/inbox-queue/arn"             = module.integration_inbox.arn
    "integration/inbox-dlq/url"               = module.integration_inbox.dlq_url
    "integration/inbox-dlq/arn"               = module.integration_inbox.dlq_arn
    "integration/deliveries-queue/url"        = module.integration_deliveries.url
    "integration/deliveries-queue/arn"        = module.integration_deliveries.arn
    "integration/deliveries-dlq/url"          = module.integration_deliveries.dlq_url
    "integration/deliveries-dlq/arn"          = module.integration_deliveries.dlq_arn
    "integration/webhooks-secret-prefix/name" = local.webhooks_secret_prefix
    "assistance/table/name"                   = module.assistance_table.name
    "assistance/table/arn"                    = module.assistance_table.arn
    "assistance/suggestions-queue/url"        = module.assistance_suggestions.url
    "assistance/suggestions-queue/arn"        = module.assistance_suggestions.arn
    "assistance/suggestions-dlq/url"          = module.assistance_suggestions.dlq_url
    "assistance/suggestions-dlq/arn"          = module.assistance_suggestions.dlq_arn
    "assistance/inbox-queue/url"              = module.assistance_inbox.url
    "assistance/inbox-queue/arn"              = module.assistance_inbox.arn
    "assistance/inbox-dlq/url"                = module.assistance_inbox.dlq_url
    "assistance/inbox-dlq/arn"                = module.assistance_inbox.dlq_arn
    "assistance/openai-key/secret-arn"        = aws_secretsmanager_secret.assistance_provider_key["openai"].arn
    "assistance/anthropic-key/secret-arn"     = aws_secretsmanager_secret.assistance_provider_key["anthropic"].arn
    "temporal/database/address"               = module.temporal_database.address
    "temporal/database/port"                  = tostring(module.temporal_database.port)
    "temporal/database/username"              = module.temporal_database.username
    "temporal/database/secret-arn"            = module.temporal_database.secret_arn
    "integration/webhooks-secret-prefix/arn"  = "arn:${data.aws_partition.current.partition}:secretsmanager:${var.region}:${data.aws_caller_identity.current.account_id}:secret:${local.webhooks_secret_prefix}*"
  }
}
