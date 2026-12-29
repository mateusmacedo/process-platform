locals {
  panel_origin  = "panel"
  static_origin = "static"
  all_methods   = ["GET", "HEAD", "OPTIONS", "PUT", "POST", "PATCH", "DELETE"]
  read_methods  = ["GET", "HEAD"]

  logs_bucket_name = "${var.name}-edge-logs"
}

# NOTE: as políticas gerenciadas da AWS, pelo ID que ela documenta: `optimized`
# segue o Cache-Control do objeto; `disabled` não guarda nada; `all_viewer` leva
# à origem tudo o que o navegador mandou, inclusive o Host e os cookies.
locals {
  managed_policies = {
    cache_optimized           = "658327ea-f89d-4fab-a63d-7e88639e58f6"
    cache_disabled            = "4135ea2d-6df8-44a3-9df3-4b5a84be39ad"
    origin_request_all_viewer = "216adef6-5c7f-47e4-b989-5492eafa07d3"
  }
}

resource "aws_cloudfront_origin_access_control" "static" {
  name                              = "${var.name}-static"
  description                       = "Leitura dos arquivos estáticos pela distribuição"
  origin_access_control_origin_type = "s3"
  signing_behavior                  = "always"
  signing_protocol                  = "sigv4"
}

# WHY: o S3 não manda os cabeçalhos de segurança que o painel põe em toda
# resposta (next.config.js); sem esta política, o arquivo perderia a proteção ao
# trocar de origem.
resource "aws_cloudfront_response_headers_policy" "static" {
  name    = "${var.name}-static"
  comment = "Os mesmos cabecalhos do painel nos arquivos que saem do S3"

  security_headers_config {
    content_type_options {
      override = true
    }

    referrer_policy {
      referrer_policy = "same-origin"
      override        = true
    }

    frame_options {
      frame_option = "DENY"
      override     = true
    }

    content_security_policy {
      content_security_policy = "frame-ancestors 'none'"
      override                = true
    }

    strict_transport_security {
      access_control_max_age_sec = 63072000
      include_subdomains         = true
      override                   = true
    }
  }

  custom_headers_config {
    items {
      header   = "Permissions-Policy"
      value    = "camera=(), geolocation=(), microphone=(), payment=(), usb=()"
      override = true
    }
  }
}

# WHY: só os arquivos estáticos têm cache. Tela e resposta de API dependem da
# sessão de quem pede, e guardá-las na borda entregaria os dados de uma pessoa a
# outra.
resource "aws_cloudfront_distribution" "this" {
  comment         = var.name
  aliases         = [var.domain_name]
  enabled         = true
  is_ipv6_enabled = true
  http_version    = "http2and3"
  price_class     = "PriceClass_All"

  origin {
    origin_id   = local.panel_origin
    domain_name = var.origin.domain_name

    custom_origin_config {
      http_port              = var.origin.protocol == "http" ? var.origin.port : 80
      https_port             = var.origin.protocol == "https" ? var.origin.port : 443
      origin_protocol_policy = "${var.origin.protocol}-only"
      origin_ssl_protocols   = ["TLSv1.2"]
      origin_read_timeout    = var.origin_read_timeout_seconds
    }

    custom_header {
      name  = var.origin_verify_header.name
      value = var.origin_verify_header.value
    }
  }

  origin {
    origin_id                = local.static_origin
    domain_name              = var.static_bucket_domain_name
    origin_access_control_id = aws_cloudfront_origin_access_control.static.id
  }

  default_cache_behavior {
    target_origin_id         = local.panel_origin
    viewer_protocol_policy   = "redirect-to-https"
    allowed_methods          = local.all_methods
    cached_methods           = local.read_methods
    compress                 = true
    cache_policy_id          = local.managed_policies.cache_disabled
    origin_request_policy_id = local.managed_policies.origin_request_all_viewer
  }

  dynamic "ordered_cache_behavior" {
    for_each = var.static_paths

    content {
      path_pattern               = ordered_cache_behavior.value
      target_origin_id           = local.static_origin
      viewer_protocol_policy     = "redirect-to-https"
      allowed_methods            = local.read_methods
      cached_methods             = local.read_methods
      compress                   = true
      cache_policy_id            = local.managed_policies.cache_optimized
      response_headers_policy_id = aws_cloudfront_response_headers_policy.static.id
    }
  }

  viewer_certificate {
    acm_certificate_arn      = var.certificate_arn
    ssl_support_method       = "sni-only"
    minimum_protocol_version = "TLSv1.2_2021"
  }

  restrictions {
    geo_restriction {
      restriction_type = "none"
    }
  }

  # WHY: o registro diz quem pediu e o que a borda respondeu, inclusive o que ela
  # atende sem chegar à origem, que o registro do balanceador não vê.
  logging_config {
    bucket          = aws_s3_bucket.logs.bucket_domain_name
    prefix          = "${var.name}/"
    include_cookies = false
  }

  tags = merge(var.tags, { Name = var.name })

  depends_on = [aws_s3_bucket_ownership_controls.logs]
}
