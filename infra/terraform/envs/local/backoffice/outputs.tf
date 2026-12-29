output "panel_url" {
  description = "Origem do painel no navegador."
  value       = local.contract["backoffice/panel/base-url"]
}

output "panel_check_url" {
  description = "Endereço por onde as conferências pedem o painel: o nome da borda, que responde com ela ou sem ela."
  value       = local.contract["backoffice/edge/base-url"]
}

output "panel_mode" {
  description = "Modo do painel que está no ar: `production` ou `development`."
  value       = module.panel_release.mode
}

output "panel_image_tag" {
  description = "Versão do painel de produção; vazia enquanto nenhuma foi publicada."
  value       = module.panel_release.image_tag == null ? "" : module.panel_release.image_tag
}

output "panel_previous_image_tag" {
  description = "Versão anterior do painel, a que o alvo panel:rollback põe no ar; vazia sem anterior."
  value       = module.panel_release.previous_image_tag == null ? "" : module.panel_release.previous_image_tag
}

output "bff_image_tag" {
  description = "Tag da imagem do backoffice-bff que está no ar."
  value       = local.image_tag
}
