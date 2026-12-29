# NOTE: a entrada privada dos serviços de container (ADR 0066): a API Gateway
# chega pelo VPC Link ao balanceador interno, e só ele alcança os serviços. O
# listener e a API são de cada serviço (L4).
locals {
  private_listener_ports = { from = 9400, to = 9499 }
  private_service_ports  = { from = 8081, to = 8099 }
}

resource "aws_security_group" "vpc_link" {
  name        = "${local.name}-vpc-link"
  description = "API Gateway VPC link: egress only to the internal load balancer"
  vpc_id      = module.network.vpc_id

  tags = { Name = "${local.name}-vpc-link" }
}

resource "aws_security_group" "private_alb" {
  name        = "${local.name}-private-alb"
  description = "Internal load balancer: ingress only from the VPC link"
  vpc_id      = module.network.vpc_id

  tags = { Name = "${local.name}-private-alb" }
}

resource "aws_security_group" "private_services" {
  name        = "${local.name}-private-services"
  description = "Private container services: ingress only from the internal load balancer"
  vpc_id      = module.network.vpc_id

  tags = { Name = "${local.name}-private-services" }
}

# WORKAROUND(floci-2.6.0): a referência "<conta>/sg-..." é a mesma das regras do
# main.tf; sem a conta, o plan nunca converge.
resource "aws_vpc_security_group_egress_rule" "vpc_link_to_private_alb" {
  security_group_id            = aws_security_group.vpc_link.id
  description                  = "Service listeners of the internal load balancer"
  ip_protocol                  = "tcp"
  from_port                    = local.private_listener_ports.from
  to_port                      = local.private_listener_ports.to
  referenced_security_group_id = "000000000000/${aws_security_group.private_alb.id}"
}

resource "aws_vpc_security_group_ingress_rule" "private_alb_from_vpc_link" {
  security_group_id            = aws_security_group.private_alb.id
  description                  = "Requests from the API Gateway VPC link"
  ip_protocol                  = "tcp"
  from_port                    = local.private_listener_ports.from
  to_port                      = local.private_listener_ports.to
  referenced_security_group_id = "000000000000/${aws_security_group.vpc_link.id}"
}

resource "aws_vpc_security_group_egress_rule" "private_alb_to_services" {
  security_group_id            = aws_security_group.private_alb.id
  description                  = "Requests and health checks to the private services"
  ip_protocol                  = "tcp"
  from_port                    = local.private_service_ports.from
  to_port                      = local.private_service_ports.to
  referenced_security_group_id = "000000000000/${aws_security_group.private_services.id}"
}

resource "aws_vpc_security_group_ingress_rule" "private_services_from_alb" {
  security_group_id            = aws_security_group.private_services.id
  description                  = "Requests and health checks from the internal load balancer"
  ip_protocol                  = "tcp"
  from_port                    = local.private_service_ports.from
  to_port                      = local.private_service_ports.to
  referenced_security_group_id = "000000000000/${aws_security_group.private_alb.id}"
}

resource "aws_vpc_security_group_egress_rule" "private_services_all" {
  security_group_id = aws_security_group.private_services.id
  description       = "Image pulls, identity provider and AWS APIs"
  ip_protocol       = "-1"
  cidr_ipv4         = "0.0.0.0/0"
}

# NOTE: a VPC local só tem subnets públicas; o esquema interno dá ao balanceador
# só endereços privados delas.
module "private_alb" {
  source = "../../../modules/alb"

  name               = "${local.name}-private"
  internal           = true
  subnet_ids         = module.network.public_subnet_ids
  security_group_ids = [aws_security_group.private_alb.id]

  access_logs_force_destroy = true
}

resource "aws_apigatewayv2_vpc_link" "private" {
  name               = "${local.name}-private"
  subnet_ids         = module.network.public_subnet_ids
  security_group_ids = [aws_security_group.vpc_link.id]
}
