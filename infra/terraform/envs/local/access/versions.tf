terraform {
  required_version = ">= 1.11"

  required_providers {
    aws = {
      source  = "hashicorp/aws"
      version = "~> 6.60"
    }
    external = {
      source  = "hashicorp/external"
      version = "~> 2.3"
    }
  }

  # WHY: state em arquivo, como no env platform (ADR 0011).
  backend "local" {}
}
