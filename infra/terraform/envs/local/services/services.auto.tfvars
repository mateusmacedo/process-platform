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
# process-platform-floci, a das tasks do ECS local; o Temporal é o do env temporal,
# pelo nome do Cloud Map que o contrato traz (temporal/frontend/address); os
# endereços do contrato que apontam para o Floci do host (as APIs do process e
# do access e o OAuth do pool) trocam localhost:4566 por floci:4566 (parameter_host). O
# worker lê a run-inbox, grava a projeção na tabela do run e lê as versões no
# process e o diretório no access com o client de máquina do run, cujo segredo
# ele lê no Secrets Manager (ADR 0033 e ADR 0040). A tag da imagem é o build id do Worker
# Versioning (ADR 0029): depois do apply, pnpm nx promote run-worker marca a
# versão como a corrente.
#
# activity-worker (ADR 0044): worker de atividades do Temporal em Go, sem
# tráfego, só no ECS, na fila activity-standard, sem Worker Versioning (a
# compatibilidade é o nome versionado da atividade). A saúde é o subcomando do
# próprio binário, porque a imagem distroless não tem curl. Lê e grava a
# própria tabela (efeitos, vagas e janela por minuto), lê só os segredos do
# prefixo das conexões e envia e-mail pelo SES só com o remetente da plataforma
# (condição ses:FromAddress). HTTP_PRIVATE_ALLOWLIST (host:porta internos que o
# conector HTTP pode chamar) só vale com STAGE=local e libera só o próprio
# Floci (floci:4566), o destino do smoke:activities do run-worker.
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
    # WHY: opcional (ADR 0052): sem a pilha de observabilidade, o worker sobe sem
    # tracing.
    optional_environment_parameters = {
      OTEL_EXPORTER_OTLP_ENDPOINT = "observability/otlp/endpoint"
    }
    environment_parameters = {
      TEMPORAL_ADDRESS       = "temporal/frontend/address"
      TEMPORAL_NAMESPACE     = "temporal/namespace/name"
      RUN_INBOX_QUEUE_URL    = "run/inbox-queue/url"
      RUN_TABLE_NAME         = "run/table/name"
      PROCESS_BASE_URL       = "process/api/base-url"
      ACCESS_BASE_URL        = "access/api/base-url"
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
        actions             = ["dynamodb:GetItem", "dynamodb:PutItem", "dynamodb:DeleteItem", "dynamodb:ConditionCheckItem", "dynamodb:Query"]
        resource_parameters = ["run/table/arn"]
      },
      {
        actions             = ["dynamodb:Query"]
        resource_parameters = ["run/table/index-arn"]
      },
      {
        actions             = ["secretsmanager:GetSecretValue"]
        resource_parameters = ["run/cognito-client/secret-arn"]
      },
    ]
  }

  activity-worker = {
    stages               = { ecs = 100 }
    load_balancer        = false
    health_check_command = ["CMD", "/activity-worker", "health"]
    environment = {
      AWS_ENDPOINT_URL       = "http://floci:4566"
      AWS_REGION             = "us-east-1"
      AWS_ACCESS_KEY_ID      = "test"
      AWS_SECRET_ACCESS_KEY  = "test"
      STAGE                  = "local"
      HTTP_PRIVATE_ALLOWLIST = "floci:4566"
    }
    # WHY: opcional (ADR 0052): sem a pilha de observabilidade, o worker sobe sem
    # tracing.
    optional_environment_parameters = {
      OTEL_EXPORTER_OTLP_ENDPOINT = "observability/otlp/endpoint"
    }
    environment_parameters = {
      TEMPORAL_ADDRESS         = "temporal/frontend/address"
      TEMPORAL_NAMESPACE       = "temporal/namespace/name"
      ACTIVITY_TABLE_NAME      = "activity-worker/table/name"
      CONNECTION_SECRET_PREFIX = "process/connections-secret-prefix/name"
      SES_SENDER_ADDRESS       = "platform/ses/sender-address"
    }
    task_permissions = [
      {
        actions             = ["dynamodb:GetItem", "dynamodb:PutItem", "dynamodb:UpdateItem", "dynamodb:DeleteItem"]
        resource_parameters = ["activity-worker/table/arn"]
      },
      {
        actions             = ["secretsmanager:GetSecretValue"]
        resource_parameters = ["process/connections-secret-prefix/arn"]
      },
      {
        actions             = ["ses:SendEmail"]
        resource_parameters = ["platform/ses-identities/arn"]
        conditions = [
          {
            test             = "StringEquals"
            variable         = "ses:FromAddress"
            value_parameters = ["platform/ses/sender-address"]
          },
        ]
      },
    ]
  }
}
