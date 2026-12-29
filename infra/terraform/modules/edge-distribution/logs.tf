locals {
  edge_logs_bucket_name = "${var.name}-edge-logs"
  s3_logs_bucket_name   = "${var.name}-s3-access-logs"

  log_bucket_ids = {
    edge_logs      = aws_s3_bucket.edge_logs.id
    s3_access_logs = aws_s3_bucket.s3_access_logs.id
  }

  account_id = split(":", aws_cloudfront_distribution.this.arn)[4]

  # WHY: lista do que entra, e não do que sai. A consulta do endereço, o Referer e
  # os cookies ficam fora: são os campos que podem levar dado de quem usa o painel.
  edge_log_fields = [
    "date",
    "time",
    "x-edge-location",
    "sc-bytes",
    "c-ip",
    "cs-method",
    "cs(Host)",
    "cs-uri-stem",
    "sc-status",
    "cs(User-Agent)",
    "x-edge-result-type",
    "x-edge-request-id",
    "x-host-header",
    "cs-protocol",
    "cs-bytes",
    "time-taken",
    "ssl-protocol",
    "x-edge-response-result-type",
    "cs-protocol-version",
    "time-to-first-byte",
    "x-edge-detailed-result-type",
    "sc-content-type",
  ]
}

resource "aws_s3_bucket" "edge_logs" {
  bucket        = local.edge_logs_bucket_name
  force_destroy = var.access_logs_force_destroy

  tags = merge(var.tags, { Name = local.edge_logs_bucket_name })
}

resource "aws_s3_bucket" "s3_access_logs" {
  bucket        = local.s3_logs_bucket_name
  force_destroy = var.access_logs_force_destroy

  tags = merge(var.tags, { Name = local.s3_logs_bucket_name })
}

# WHY: quem lê ou apaga o registro também fica registrado; o destino é um bucket
# próprio para o registro não gerar registro de si mesmo, como no módulo `alb`.
resource "aws_s3_bucket_logging" "edge_logs" {
  bucket        = aws_s3_bucket.edge_logs.id
  target_bucket = aws_s3_bucket.s3_access_logs.id
  target_prefix = "${local.edge_logs_bucket_name}/"

  depends_on = [aws_s3_bucket_policy.s3_access_logs]
}

resource "aws_s3_bucket_public_access_block" "logs" {
  for_each = local.log_bucket_ids

  bucket = each.value

  block_public_acls       = true
  block_public_policy     = true
  ignore_public_acls      = true
  restrict_public_buckets = true
}

resource "aws_s3_bucket_ownership_controls" "logs" {
  for_each = local.log_bucket_ids

  bucket = each.value

  rule {
    object_ownership = "BucketOwnerEnforced"
  }
}

resource "aws_s3_bucket_server_side_encryption_configuration" "logs" {
  for_each = local.log_bucket_ids

  bucket = each.value

  rule {
    apply_server_side_encryption_by_default {
      sse_algorithm = "AES256"
    }
  }
}

resource "aws_s3_bucket_versioning" "logs" {
  for_each = local.log_bucket_ids

  bucket = each.value

  versioning_configuration {
    status = "Enabled"
  }
}

resource "aws_s3_bucket_lifecycle_configuration" "logs" {
  for_each = local.log_bucket_ids

  bucket = each.value

  rule {
    id     = "expire-logs"
    status = "Enabled"

    filter {}

    expiration {
      days = var.access_logs_retention_days
    }

    noncurrent_version_expiration {
      noncurrent_days = var.access_logs_retention_days
    }
  }

  depends_on = [aws_s3_bucket_versioning.logs]
}

data "aws_iam_policy_document" "edge_logs" {
  statement {
    sid       = "AllowEdgeLogDelivery"
    actions   = ["s3:PutObject"]
    resources = ["${aws_s3_bucket.edge_logs.arn}/*"]

    principals {
      type        = "Service"
      identifiers = ["delivery.logs.amazonaws.com"]
    }

    condition {
      test     = "StringEquals"
      variable = "s3:x-amz-acl"
      values   = ["bucket-owner-full-control"]
    }

    condition {
      test     = "StringEquals"
      variable = "aws:SourceAccount"
      values   = [local.account_id]
    }

    condition {
      test     = "ArnLike"
      variable = "aws:SourceArn"
      values   = [aws_cloudwatch_log_delivery_source.edge.arn]
    }
  }

  statement {
    sid     = "DenyInsecureTransport"
    effect  = "Deny"
    actions = ["s3:*"]
    resources = [
      aws_s3_bucket.edge_logs.arn,
      "${aws_s3_bucket.edge_logs.arn}/*",
    ]

    principals {
      type        = "*"
      identifiers = ["*"]
    }

    condition {
      test     = "Bool"
      variable = "aws:SecureTransport"
      values   = ["false"]
    }
  }
}

resource "aws_s3_bucket_policy" "edge_logs" {
  bucket = aws_s3_bucket.edge_logs.id
  policy = data.aws_iam_policy_document.edge_logs.json

  depends_on = [aws_s3_bucket_public_access_block.logs]
}

data "aws_iam_policy_document" "s3_access_logs" {
  statement {
    sid       = "AllowS3ServerAccessLogDelivery"
    actions   = ["s3:PutObject"]
    resources = ["${aws_s3_bucket.s3_access_logs.arn}/*"]

    principals {
      type        = "Service"
      identifiers = ["logging.s3.amazonaws.com"]
    }

    condition {
      test     = "ArnLike"
      variable = "aws:SourceArn"
      values   = [aws_s3_bucket.edge_logs.arn]
    }
  }

  statement {
    sid     = "DenyInsecureTransport"
    effect  = "Deny"
    actions = ["s3:*"]
    resources = [
      aws_s3_bucket.s3_access_logs.arn,
      "${aws_s3_bucket.s3_access_logs.arn}/*",
    ]

    principals {
      type        = "*"
      identifiers = ["*"]
    }

    condition {
      test     = "Bool"
      variable = "aws:SecureTransport"
      values   = ["false"]
    }
  }
}

resource "aws_s3_bucket_policy" "s3_access_logs" {
  bucket = aws_s3_bucket.s3_access_logs.id
  policy = data.aws_iam_policy_document.s3_access_logs.json

  depends_on = [aws_s3_bucket_public_access_block.logs]
}

# WHY: o registro diz quem pediu e o que a borda respondeu, inclusive o que ela
# atende sem chegar à origem, que o registro do balanceador não vê. É a entrega
# pela CloudWatch (v2), que grava pela política do bucket, sem ACL.
# NOTE: o CloudFront só aceita esta configuração em us-east-1.
resource "aws_cloudwatch_log_delivery_source" "edge" {
  name         = "${var.name}-edge"
  log_type     = "ACCESS_LOGS"
  resource_arn = aws_cloudfront_distribution.this.arn

  tags = var.tags
}

resource "aws_cloudwatch_log_delivery_destination" "edge" {
  name          = "${var.name}-edge"
  output_format = "json"

  delivery_destination_configuration {
    destination_resource_arn = aws_s3_bucket.edge_logs.arn
  }

  tags = var.tags
}

resource "aws_cloudwatch_log_delivery" "edge" {
  delivery_source_name     = aws_cloudwatch_log_delivery_source.edge.name
  delivery_destination_arn = aws_cloudwatch_log_delivery_destination.edge.arn
  record_fields            = local.edge_log_fields

  tags = var.tags

  depends_on = [aws_s3_bucket_policy.edge_logs]
}
