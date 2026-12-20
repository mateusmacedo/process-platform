vpc_cidr = "10.20.0.0/16"

public_subnets = {
  us-east-1a = "10.20.0.0/24"
  us-east-1b = "10.20.1.0/24"
}

# NOTE: temporal-server e temporal-admin-tools guardam o espelho das imagens
# oficiais do Temporal (L3), que o env temporal usa (ADR 0029).
container_services = ["run-worker", "activity-worker", "temporal-server", "temporal-admin-tools"]

# Estágio 3 (EKS): TF_VAR_enable_eks=true no apply da plataforma.
enable_eks = false
