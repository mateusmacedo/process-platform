output "mode" {
  description = "Modo que fica no ar."
  value       = local.mode

  precondition {
    condition     = local.mode != "production" || local.image_is_published
    error_message = "A imagem de produção do painel (${coalesce(local.image_tag, "nenhuma registrada")}) não está no repositório. Publique com `pnpm nx docker:run backoffice`."
  }
}

output "image_tag" {
  description = "Tag da imagem de produção; nula enquanto nenhuma foi publicada."
  value       = local.image_tag
}

output "previous_image_tag" {
  description = "Tag da versão anterior, a que a volta põe no ar; nula sem anterior ou quando a imagem dela saiu do repositório."
  value       = local.previous_image_tag
}

output "record" {
  description = "O que gravar no contrato depois que a troca termina."
  value = tomap({
    for key, value in {
      "mode"               = local.mode
      "image-tag"          = local.image_tag
      "previous-image-tag" = local.previous_image_tag
    } : key => value if value != null
  })
}
