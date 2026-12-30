package dev.processplatform.access.adapters.in.rest;

import java.util.List;

/** Os códigos das permissões, sem nome nem e-mail de quem as tem. */
public record MemberPermissionsResponse(List<String> permissions) {
}
