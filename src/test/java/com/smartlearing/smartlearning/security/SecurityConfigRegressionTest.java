package com.smartlearing.smartlearning.security;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SecurityConfigRegressionTest {

  @Test
  void securityConfigDoesNotBypassWsAndUploadsViaWebIgnoring() throws Exception {
    String source = Files.readString(Path.of(
        "src/main/java/com/smartlearing/smartlearning/security/SecurityConfig.java"
    ));

    assertFalse(source.contains("web.ignoring()"));
    assertTrue(source.contains(".requestMatchers(\"/ws/**\").permitAll()"));
    assertTrue(source.contains("\"/uploads/**\")"));
  }
}
