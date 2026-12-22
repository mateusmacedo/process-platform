mock_provider "aws" {}

variables {
  listener_arn  = "arn:aws:elasticloadbalancing:us-east-1:111122223333:listener/app/x/1/2"
  priority      = 100
  host_headers  = ["backoffice-bff.process-platform.local"]
  path_patterns = ["/backoffice-bff", "/backoffice-bff/*"]
  target_groups = {
    ec2 = { arn = "arn:aws:elasticloadbalancing:us-east-1:111122223333:targetgroup/backoffice-bff-ec2/1", weight = 50 }
    ecs = { arn = "arn:aws:elasticloadbalancing:us-east-1:111122223333:targetgroup/backoffice-bff-ecs/2", weight = 50 }
  }
}

run "weighted_rules" {
  command = plan

  assert {
    condition     = aws_lb_listener_rule.this["host"].priority == 100 && aws_lb_listener_rule.this["path"].priority == 101
    error_message = "Host usa priority e path usa priority + 1."
  }

  assert {
    condition     = length(aws_lb_listener_rule.this["path"].action[0].forward[0].target_group) == 2
    error_message = "A regra encaminha com peso para os dois estágios."
  }
}

run "path_rule_only" {
  command = plan

  variables {
    host_headers = []
  }

  assert {
    condition     = !contains(keys(aws_lb_listener_rule.this), "host") && contains(keys(aws_lb_listener_rule.this), "path")
    error_message = "Sem host, só a regra de path."
  }
}

run "rejects_zero_weight_sum" {
  command = plan

  variables {
    target_groups = { ecs = { arn = "arn:aws:elasticloadbalancing:us-east-1:111122223333:targetgroup/backoffice-bff-ecs/2", weight = 0 } }
  }

  expect_failures = [var.target_groups]
}
