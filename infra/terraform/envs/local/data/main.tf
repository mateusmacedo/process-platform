locals {
  name = "playground-local"

  tags = {
    app        = "playground"
    stage      = "local"
    layer      = "data"
    managed-by = "terraform"
  }
}

# Dados do serviço access (ADR 0021): pessoas, vínculos com o provedor de
# identidade, workspaces, membros e papéis, numa tabela só. O índice `gsi1`
# lista todos os workspaces e os workspaces de cada pessoa.
#
# NOTE: o Floci é descartável; o destroy local precisa levar a tabela junto, por
# isso a proteção contra exclusão fica desligada aqui.
module "access_table" {
  source = "../../../modules/dynamodb-table"

  name                = "${local.name}-access"
  deletion_protection = false
  global_secondary_indexes = [
    { name = "gsi1", hash_key = "gsi1pk", range_key = "gsi1sk" },
  ]
}

# NOTE: dados do serviço board (ADR 0030): quadros, colunas, cartões, idempotência
# e outbox numa tabela só, desenhada no README do serviço (seção "Dados"). O
# `gsi1` lista os cartões de uma coluna por posição, e o `gsi2`, os quadros do
# workspace. O stream alimenta o publicador da outbox, e o TTL limpa a
# idempotência e a outbox (ADR 0032).
module "board_table" {
  source = "../../../modules/dynamodb-table"

  name                = "${local.name}-board"
  deletion_protection = false
  stream_view_type    = "NEW_AND_OLD_IMAGES"
  ttl_attribute       = "expiresAt"
  global_secondary_indexes = [
    { name = "gsi1", hash_key = "gsi1pk", range_key = "gsi1sk" },
    { name = "gsi2", hash_key = "gsi2pk", range_key = "gsi2sk" },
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

# NOTE: dados do serviço process (ADR 0030 e ADR 0039): definições, ponteiro e
# histórico do rascunho, versões publicadas e idempotência numa tabela só,
# desenhada no README do serviço (seção "Dados"). O `gsi1` lista as definições do
# workspace, e o TTL limpa a idempotência (ADR 0032).
module "process_table" {
  source = "../../../modules/dynamodb-table"

  name                = "${local.name}-process"
  deletion_protection = false
  ttl_attribute       = "expiresAt"
  global_secondary_indexes = [
    { name = "gsi1", hash_key = "gsi1pk", range_key = "gsi1sk" },
  ]
}

# NOTE: o grafo de cada revisão do rascunho do process, um objeto imutável por
# revisão (ADR 0039). O painel nunca fala com o bucket. O Floci é descartável, e
# o destroy local leva os objetos junto.
module "process_drafts" {
  source = "../../../modules/s3-bucket"

  name          = "${local.name}-process-drafts"
  force_destroy = true
}

# NOTE: o contrato da camada de dados (L2); os serviços leem só daqui (ADR 0004).
module "contract" {
  source = "../../../modules/ssm-contract"

  stage  = "local"
  region = var.region
  layer  = "L2"

  parameters = {
    "access/table/name"             = module.access_table.name
    "access/table/arn"              = module.access_table.arn
    "board/table/name"              = module.board_table.name
    "board/table/arn"               = module.board_table.arn
    "board/table/stream-arn"        = module.board_table.stream_arn
    "board/attachments-bucket/name" = module.board_attachments.name
    "board/attachments-bucket/arn"  = module.board_attachments.arn
    "process/table/name"            = module.process_table.name
    "process/table/arn"             = module.process_table.arn
    "process/drafts-bucket/name"    = module.process_drafts.name
    "process/drafts-bucket/arn"     = module.process_drafts.arn
  }
}
