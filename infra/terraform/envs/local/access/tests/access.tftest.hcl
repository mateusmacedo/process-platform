mock_provider "aws" {
  mock_data "aws_iam_policy_document" {
    defaults = {
      json = "{}"
    }
  }
}

mock_provider "external" {}

variables {
  image_tag = "test"
}

override_data {
  target = data.aws_ssm_parameters_by_path.contract
  values = {
    names = [
      "/process-platform/local/us-east-1/platform/vpc/id",
      "/process-platform/local/us-east-1/platform/public-subnets/ids",
      "/process-platform/local/us-east-1/platform/ecs-cluster/arn",
      "/process-platform/local/us-east-1/platform/private-services-security-group/id",
      "/process-platform/local/us-east-1/platform/private-alb/arn",
      "/process-platform/local/us-east-1/platform/private-vpc-link/id",
      "/process-platform/local/us-east-1/platform/alb/certificate-arn",
      "/process-platform/local/us-east-1/platform/cognito-user-pool/id",
      "/process-platform/local/us-east-1/platform/cognito-user-pool/arn",
      "/process-platform/local/us-east-1/platform/cognito-user-pool/issuer",
      "/process-platform/local/us-east-1/backoffice/cognito-client/id",
      "/process-platform/local/us-east-1/run/cognito-client/id",
      "/process-platform/local/us-east-1/board/cognito-client/id",
      "/process-platform/local/us-east-1/integration/cognito-client/id",
      "/process-platform/local/us-east-1/assistance/cognito-client/id",
      "/process-platform/local/us-east-1/access/ecr-repository/url",
      "/process-platform/local/us-east-1/access/ecr-repository/arn",
      "/process-platform/local/us-east-1/access/table/name",
      "/process-platform/local/us-east-1/access/table/arn",
    ]
    values = [
      "vpc-0001",
      "subnet-0001,subnet-0002",
      "arn:aws:ecs:us-east-1:111122223333:cluster/test",
      "sg-0001",
      "arn:aws:elasticloadbalancing:us-east-1:111122223333:loadbalancer/app/test/0001",
      "vpclink-0001",
      "arn:aws:acm:us-east-1:111122223333:certificate/test",
      "us-east-1_test",
      "arn:aws:cognito-idp:us-east-1:111122223333:userpool/us-east-1_test",
      "http://localhost:4566/us-east-1_test",
      "backoffice-client",
      "run-client",
      "board-client",
      "integration-client",
      "assistance-client",
      "111122223333.dkr.ecr.us-east-1.amazonaws.com/process-platform-access",
      "arn:aws:ecr:us-east-1:111122223333:repository/process-platform-access",
      "access-table",
      "arn:aws:dynamodb:us-east-1:111122223333:table/access-table",
    ]
  }
}

override_module {
  target = module.service
  outputs = {
    task_role_name   = "access-task"
    target_group_arn = "arn:aws:elasticloadbalancing:us-east-1:111122223333:targetgroup/access/0001"
  }
}

override_module {
  target = module.entry
  outputs = {
    api_id = "api0001"
  }
}

override_module {
  target = module.contract
}

# WHY: as listas são as chamadas do código do access (adapters/out); os itens de
# uma transação pedem a ação de cada um. O Floci não cobra a política, então só
# este teste acusa a ação que falta.
run "task_policy_matches_the_calls_of_the_service" {
  command = plan

  assert {
    condition = toset(flatten([
      for statement in data.aws_iam_policy_document.task.statement : statement.actions
      if contains(statement.resources, "arn:aws:dynamodb:us-east-1:111122223333:table/access-table")
      ])) == toset([
      "dynamodb:GetItem",
      "dynamodb:PutItem",
      "dynamodb:UpdateItem",
      "dynamodb:DeleteItem",
      "dynamodb:Query",
      "dynamodb:Scan",
    ])
    error_message = "Na tabela, o access usa GetItem, PutItem, UpdateItem, DeleteItem, Query e Scan."
  }

  assert {
    condition = toset(flatten([
      for statement in data.aws_iam_policy_document.task.statement : statement.actions
      if contains(statement.resources, "arn:aws:dynamodb:us-east-1:111122223333:table/access-table/index/gsi1")
    ])) == toset(["dynamodb:Query"])
    error_message = "No índice, o access só consulta."
  }

  assert {
    condition = toset(flatten([
      for statement in data.aws_iam_policy_document.task.statement : statement.actions
      if contains(statement.resources, "arn:aws:cognito-idp:us-east-1:111122223333:userpool/us-east-1_test")
      ])) == toset([
      "cognito-idp:AdminCreateUser",
      "cognito-idp:AdminGetUser",
      "cognito-idp:AdminDisableUser",
      "cognito-idp:AdminEnableUser",
      "cognito-idp:AdminUserGlobalSignOut",
      "cognito-idp:AdminAddUserToGroup",
      "cognito-idp:AdminRemoveUserFromGroup",
      "cognito-idp:ListUsersInGroup",
    ])
    error_message = "No diretório de pessoas, o access usa só as oito ações de administração que chama."
  }

  assert {
    condition = toset(flatten([
      for statement in data.aws_iam_policy_document.task.statement : statement.resources
      ])) == toset([
      "arn:aws:dynamodb:us-east-1:111122223333:table/access-table",
      "arn:aws:dynamodb:us-east-1:111122223333:table/access-table/index/gsi1",
      "arn:aws:cognito-idp:us-east-1:111122223333:userpool/us-east-1_test",
    ])
    error_message = "A política da tarefa só alcança a tabela, o índice dela e o diretório de pessoas."
  }
}
