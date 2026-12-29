output "api_url" {
  description = "Endereço do access, o mesmo do SSM."
  value       = "${local.floci_from_host}/_aws/execute-api/${module.entry.api_id}/$default"
}

output "traffic_target" {
  description = "Quem atende o access: container ou lambda."
  value       = module.entry.traffic_target
}

output "image_tag" {
  description = "Tag da imagem no ar."
  value       = local.image_tag
}

output "target_group_arn" {
  description = "Target group das instâncias do access."
  value       = module.service.target_group_arn
}

output "min_instances" {
  description = "Mínimo de instâncias no ar."
  value       = var.autoscaling.min
}
