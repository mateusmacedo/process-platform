package dev.processplatform.access.adapters.in.rest;

import jakarta.validation.constraints.NotNull;

public record AgentOperatorsRequest(@NotNull Boolean enabled) {
}
