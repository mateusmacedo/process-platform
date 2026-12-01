package dev.playground.access.config;

import io.smallrye.config.ConfigMapping;

@ConfigMapping(prefix = "access")
public interface AccessConfig {

  String tableName();

  String platformAdminGroup();
}
