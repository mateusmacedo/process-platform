# Registro versionado dos serviços de container (L4): estágio, peso no ALB e
# faixa reservada de prioridades (cada serviço usa priority e priority + 1).
# Cada serviço atrás do ALB reserva aqui uma faixa de 10 prioridades a partir
# de 100 e um NodePort a partir de 30100; o serviço sem ALB (load_balancer =
# false, um worker de fila) não reserva faixa e roda só no estágio ecs.
#
# Estágios (ADR 0008): { ec2 = 100 } é o estágio 1, { ecs = 100 } o 2 e
# { eks = 100 } o 3 (este exige enable_eks = true na plataforma). Migração
# blue/green, um apply por passo: { ec2 = 100, ecs = 0 } sobe o novo fora do
# roteamento, { ec2 = 50, ecs = 50 } divide, { ec2 = 0, ecs = 100 } tira o
# antigo da regra e { ecs = 100 } o destrói.

# run-worker (ADR 0029 e ADR 0040): sem tráfego, só no ECS, com a saúde em
# /health/live (reiniciar a task não resolve o Temporal fora do ar).
# NOTE: o endpoint e as credenciais fictícias levam o SDK ao Floci pela rede
# playground-floci, a das tasks do ECS local e do Temporal (temporal:7233); os
# endereços do contrato que apontam para o Floci do host (a API do process e o
# OAuth do pool) trocam localhost:4566 por floci:4566 (parameter_host). O
# worker lê a run-inbox, grava a projeção na tabela do run e lê as versões no
# process com o client de máquina do run, cujo segredo ele lê no Secrets
# Manager (ADR 0033 e ADR 0040). A tag da imagem é o build id do Worker
# Versioning (ADR 0029): depois do apply, pnpm nx promote run-worker marca a
# versão como a corrente.
services = {
  run-worker = {
    stages               = { ecs = 100 }
    load_balancer        = false
    health_check_command = ["CMD", "curl", "-fsS", "-o", "/dev/null", "http://127.0.0.1:8080/health/live"]
    cpu                  = 512
    memory               = 1024
    image_tag_variable   = "RUN_WORKER_BUILD_ID"
    environment = {
      AWS_ENDPOINT_URL      = "http://floci:4566"
      AWS_REGION            = "us-east-1"
      AWS_ACCESS_KEY_ID     = "test"
      AWS_SECRET_ACCESS_KEY = "test"
    }
    environment_parameters = {
      TEMPORAL_ADDRESS       = "temporal/frontend/address"
      TEMPORAL_NAMESPACE     = "temporal/namespace/name"
      RUN_INBOX_QUEUE_URL    = "run/inbox-queue/url"
      RUN_TABLE_NAME         = "run/table/name"
      PROCESS_BASE_URL       = "process/api/base-url"
      OAUTH_BASE_URL         = "platform/cognito-user-pool/oauth-base-url"
      RUN_MACHINE_CLIENT_ID  = "run/cognito-client/id"
      RUN_MACHINE_SECRET_ARN = "run/cognito-client/secret-arn"
    }
    parameter_host = {
      from = "http://localhost:4566"
      to   = "http://floci:4566"
    }
    task_permissions = [
      {
        actions             = ["sqs:ReceiveMessage", "sqs:DeleteMessage", "sqs:ChangeMessageVisibility", "sqs:GetQueueAttributes"]
        resource_parameters = ["run/inbox-queue/arn"]
      },
      {
        actions             = ["dynamodb:GetItem", "dynamodb:PutItem", "dynamodb:ConditionCheckItem", "dynamodb:Query"]
        resource_parameters = ["run/table/arn"]
      },
      {
        actions             = ["secretsmanager:GetSecretValue"]
        resource_parameters = ["run/cognito-client/secret-arn"]
      },
    ]
  }
}
