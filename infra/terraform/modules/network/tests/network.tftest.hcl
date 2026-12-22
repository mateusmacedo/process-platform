mock_provider "aws" {}

variables {
  name       = "process-platform-local"
  cidr_block = "10.20.0.0/16"
  public_subnets = {
    us-east-1a = "10.20.0.0/24"
    us-east-1b = "10.20.1.0/24"
  }
}

run "public_subnets_only" {
  command = plan

  assert {
    condition     = length(aws_subnet.public) == 2 && length(aws_route_table_association.public) == 2
    error_message = "Uma subnet pública por zona, ligadas à route table pública."
  }

  assert {
    condition = (
      length(aws_vpc_security_group_ingress_rule.alb_listener) == 2 &&
      aws_vpc_security_group_ingress_rule.alb_listener["0.0.0.0/0:443"].from_port == 443 &&
      aws_vpc_security_group_ingress_rule.alb_listener["0.0.0.0/0:80"].from_port == 80
    )
    error_message = "O SG do ALB abre só as portas dos listeners: HTTPS e o redirecionamento HTTP."
  }

  assert {
    condition     = aws_vpc_security_group_ingress_rule.services_from_alb.from_port == 8080 && aws_vpc_security_group_ingress_rule.services_from_alb.to_port == 32767
    error_message = "Os serviços aceitam do ALB a faixa de container, instância e NodePort."
  }
}

run "rejects_single_az" {
  command = plan

  variables {
    public_subnets = { us-east-1a = "10.20.0.0/24" }
  }

  expect_failures = [var.public_subnets]
}

run "references_alb_security_group_by_id" {
  command = plan

  override_resource {
    target          = aws_security_group.alb
    values          = { id = "sg-alb" }
    override_during = plan
  }

  assert {
    condition     = aws_vpc_security_group_ingress_rule.services_from_alb.referenced_security_group_id == "sg-alb"
    error_message = "Na AWS, a regra dos serviços referencia o SG do ALB só pelo id."
  }
}

run "qualifies_alb_reference_with_floci_account" {
  command = plan

  variables {
    sg_reference_account_id = "000000000000"
  }

  override_resource {
    target          = aws_security_group.alb
    values          = { id = "sg-alb" }
    override_during = plan
  }

  assert {
    condition     = aws_vpc_security_group_ingress_rule.services_from_alb.referenced_security_group_id == "000000000000/sg-alb"
    error_message = "Com o contorno do Floci ligado, a referência leva a conta, no formato que o provider lê."
  }
}
