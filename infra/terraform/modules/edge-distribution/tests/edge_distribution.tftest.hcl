mock_provider "aws" {
  mock_data "aws_iam_policy_document" {
    defaults = {
      json = "{\"Version\":\"2012-10-17\",\"Statement\":[]}"
    }
  }
}

variables {
  name            = "process-platform-test-panel"
  domain_name     = "painel.example.com"
  certificate_arn = "arn:aws:acm:us-east-1:111122223333:certificate/11111111-2222-3333-4444-555555555555"
  origin          = { domain_name = "balanceador.example.com", port = 443 }
  origin_verify_header = {
    name  = "X-Origin-Verify"
    value = "0123456789abcdef0123456789abcdef"
  }
  static_bucket_domain_name = "estaticos.s3.us-east-1.amazonaws.com"
  static_paths              = ["/_next/static/*", "/favicon.ico"]
}

run "never_caches_screens_nor_the_api" {
  command = plan

  assert {
    condition     = one(aws_cloudfront_distribution.this.default_cache_behavior).cache_policy_id == "4135ea2d-6df8-44a3-9df3-4b5a84be39ad"
    error_message = "Tela e API usam a política que não guarda nada."
  }

  assert {
    condition     = one(aws_cloudfront_distribution.this.default_cache_behavior).target_origin_id == "panel"
    error_message = "O que não é arquivo estático vai ao balanceador."
  }

  assert {
    condition     = contains(one(aws_cloudfront_distribution.this.default_cache_behavior).allowed_methods, "POST")
    error_message = "Os comandos do painel passam pela borda."
  }
}

run "serves_only_the_static_paths_from_the_bucket" {
  command = plan

  assert {
    condition     = [for behavior in aws_cloudfront_distribution.this.ordered_cache_behavior : behavior.path_pattern] == ["/_next/static/*", "/favicon.ico"]
    error_message = "Só os caminhos informados saem do bucket."
  }

  assert {
    condition = alltrue([
      for behavior in aws_cloudfront_distribution.this.ordered_cache_behavior :
      behavior.target_origin_id == "static" && toset(behavior.allowed_methods) == toset(["GET", "HEAD"])
    ])
    error_message = "O bucket só recebe leitura."
  }
}

run "requires_https_from_the_browser_and_to_the_origin" {
  command = plan

  assert {
    condition = alltrue([
      for policy in concat(
        [one(aws_cloudfront_distribution.this.default_cache_behavior).viewer_protocol_policy],
        [for behavior in aws_cloudfront_distribution.this.ordered_cache_behavior : behavior.viewer_protocol_policy],
      ) : policy == "redirect-to-https"
    ])
    error_message = "Todo caminho leva o navegador ao HTTPS."
  }

  assert {
    condition = alltrue([
      for origin in aws_cloudfront_distribution.this.origin :
      one(origin.custom_origin_config).origin_protocol_policy == "https-only" && one(origin.custom_origin_config).https_port == 443
      if origin.origin_id == "panel"
    ])
    error_message = "Por padrão, a origem também é HTTPS."
  }
}

run "keeps_an_access_log_of_its_own" {
  command = plan

  override_resource {
    target          = aws_cloudfront_distribution.this
    override_during = plan
    values          = { arn = "arn:aws:cloudfront::000000000000:distribution/ETESTE" }
  }

  assert {
    condition     = aws_cloudwatch_log_delivery_source.edge.log_type == "ACCESS_LOGS" && aws_cloudwatch_log_delivery_source.edge.resource_arn == aws_cloudfront_distribution.this.arn
    error_message = "O registro de acesso é o desta distribuição."
  }

  assert {
    condition     = aws_cloudwatch_log_delivery.edge.delivery_source_name == aws_cloudwatch_log_delivery_source.edge.name
    error_message = "O registro da distribuição tem uma entrega ligada a ele."
  }

  assert {
    condition     = aws_s3_bucket.edge_logs.bucket == "process-platform-test-panel-edge-logs" && !aws_s3_bucket.edge_logs.force_destroy
    error_message = "O registro fica num bucket próprio, protegido por padrão."
  }

  assert {
    condition     = alltrue([for controls in aws_s3_bucket_ownership_controls.logs : one(controls.rule).object_ownership == "BucketOwnerEnforced"])
    error_message = "Nenhum bucket de registro aceita ACL."
  }

  assert {
    condition     = aws_s3_bucket_logging.edge_logs.target_prefix == "process-platform-test-panel-edge-logs/" && aws_s3_bucket.s3_access_logs.bucket == "process-platform-test-panel-s3-access-logs"
    error_message = "Quem lê o registro também fica registrado, noutro bucket."
  }

  assert {
    condition     = length(setintersection(aws_cloudwatch_log_delivery.edge.record_fields, ["cs(Cookie)", "cs-uri-query", "cs(Referer)"])) == 0 && contains(aws_cloudwatch_log_delivery.edge.record_fields, "cs-uri-stem")
    error_message = "O registro leva o caminho pedido, e nunca a consulta, a página de origem nem os cookies."
  }
}

run "accepts_an_http_origin_on_request" {
  command = plan

  variables {
    origin = { domain_name = "origem.example.com", port = 8089, protocol = "http" }
  }

  assert {
    condition = alltrue([
      for origin in aws_cloudfront_distribution.this.origin :
      one(origin.custom_origin_config).origin_protocol_policy == "http-only" && one(origin.custom_origin_config).http_port == 8089
      if origin.origin_id == "panel"
    ])
    error_message = "O ambiente que não tem HTTPS até a origem o diz na variável."
  }
}

run "rejects_a_guessable_origin_header" {
  command = plan

  variables {
    origin_verify_header = { name = "X-Origin-Verify", value = "prova" }
  }

  expect_failures = [var.origin_verify_header]
}

run "rejects_a_read_timeout_shorter_than_the_heartbeat" {
  command = plan

  variables {
    origin_read_timeout_seconds = 15
  }

  expect_failures = [var.origin_read_timeout_seconds]
}

run "rejects_an_unknown_origin_protocol" {
  command = plan

  variables {
    origin = { domain_name = "origem.example.com", port = 21, protocol = "ftp" }
  }

  expect_failures = [var.origin]
}

run "rejects_a_static_path_without_the_leading_slash" {
  command = plan

  variables {
    static_paths = ["favicon.ico"]
  }

  expect_failures = [var.static_paths]
}
