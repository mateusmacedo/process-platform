terraform {
  required_version = ">= 1.11"

  required_providers {
    aws = {
      source  = "hashicorp/aws"
      version = "~> 6.60"
    }
  }

  # WHY: state em arquivo, como nos envs platform e services (ADR 0011).
  backend "local" {}
}
