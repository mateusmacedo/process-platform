locals {
  recorded_image_tag = lookup(var.recorded, "image-tag", null)

  mode      = coalesce(var.requested_mode, lookup(var.recorded, "mode", null), "development")
  image_tag = var.requested_image_tag == null ? local.recorded_image_tag : var.requested_image_tag

  # NOTE: pedir de novo a mesma versão não é uma troca: a anterior continua
  # sendo a de antes. Pedir a anterior é a volta, e as duas trocam de lugar.
  replaced_image_tag = local.image_tag == local.recorded_image_tag ? lookup(var.recorded, "previous-image-tag", null) : local.recorded_image_tag

  # WHY: a imagem anterior só serve para entregar os arquivos dela. Se saiu do
  # repositório, a versão nova sobe sem eles, em vez de não subir.
  previous_image_tag = one([for tag in [local.replaced_image_tag] : tag if tag != null && contains(var.published_image_tags, coalesce(tag, "-"))])

  image_is_published = local.image_tag != null && contains(var.published_image_tags, coalesce(local.image_tag, "-"))
}
