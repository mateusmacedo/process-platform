variables {
  published_image_tags = ["sha-1", "sha-2", "sha-3"]
}

run "first_apply_is_development" {
  command = plan

  assert {
    condition     = output.record == tomap({ mode = "development" }) && output.image_tag == null
    error_message = "Sem registro e sem pedido, sobe o modo de desenvolvimento, e não existe versão de produção."
  }
}

run "first_production_release" {
  command = plan

  variables {
    requested_mode      = "production"
    requested_image_tag = "sha-1"
    recorded            = { mode = "development" }
  }

  assert {
    condition     = output.record == tomap({ mode = "production", image-tag = "sha-1" }) && output.previous_image_tag == null
    error_message = "A primeira versão não tem anterior."
  }
}

run "new_release_remembers_the_replaced_one" {
  command = plan

  variables {
    requested_mode      = "production"
    requested_image_tag = "sha-3"
    recorded            = { mode = "production", image-tag = "sha-2", previous-image-tag = "sha-1" }
  }

  assert {
    condition     = output.image_tag == "sha-3" && output.previous_image_tag == "sha-2"
    error_message = "A anterior é a que estava no ar."
  }
}

run "same_release_again_changes_nothing" {
  command = plan

  variables {
    requested_mode      = "production"
    requested_image_tag = "sha-2"
    recorded            = { mode = "production", image-tag = "sha-2", previous-image-tag = "sha-1" }
  }

  assert {
    condition     = output.record == tomap(var.recorded)
    error_message = "Pedir a versão que já está no ar mantém o registro."
  }
}

run "rollback_swaps_the_two_releases" {
  command = plan

  variables {
    requested_image_tag = "sha-1"
    recorded            = { mode = "production", image-tag = "sha-2", previous-image-tag = "sha-1" }
  }

  assert {
    condition     = output.mode == "production" && output.image_tag == "sha-1" && output.previous_image_tag == "sha-2"
    error_message = "A volta põe a anterior no ar e guarda a que saiu."
  }
}

run "without_a_request_nothing_changes" {
  command = plan

  variables {
    recorded = { mode = "production", image-tag = "sha-2", previous-image-tag = "sha-1" }
  }

  assert {
    condition     = output.record == tomap(var.recorded)
    error_message = "A aplicação que não fala do painel mantém o modo e as versões."
  }
}

run "development_keeps_the_releases" {
  command = plan

  variables {
    requested_mode = "development"
    recorded       = { mode = "production", image-tag = "sha-2", previous-image-tag = "sha-1" }
  }

  assert {
    condition     = output.record == tomap({ mode = "development", image-tag = "sha-2", previous-image-tag = "sha-1" })
    error_message = "Trocar para o desenvolvimento não esquece as versões de produção."
  }
}

run "previous_image_gone_from_the_repository" {
  command = plan

  variables {
    requested_mode      = "production"
    requested_image_tag = "sha-3"
    recorded            = { mode = "production", image-tag = "sha-apagada" }
  }

  assert {
    condition     = output.image_tag == "sha-3" && output.previous_image_tag == null
    error_message = "Sem a imagem anterior no repositório, a versão nova sobe sem os arquivos dela."
  }
}

run "refuses_production_without_the_image" {
  command = plan

  variables {
    requested_mode      = "production"
    requested_image_tag = "sha-nunca-publicada"
  }

  expect_failures = [output.mode]
}

run "development_does_not_need_the_production_image" {
  command = plan

  variables {
    requested_mode = "development"
    recorded       = { mode = "production", image-tag = "sha-apagada" }
  }

  assert {
    condition     = output.mode == "development"
    error_message = "O modo de desenvolvimento sobe mesmo sem a imagem de produção."
  }
}

run "refuses_an_unknown_mode" {
  command = plan

  variables {
    requested_mode = "preview"
  }

  expect_failures = [var.requested_mode]
}
