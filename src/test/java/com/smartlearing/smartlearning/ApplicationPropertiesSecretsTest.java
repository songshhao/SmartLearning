package com.smartlearing.smartlearning;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ApplicationPropertiesSecretsTest {

  @Test
  void applicationPropertiesUsesPlaceholdersInsteadOfCommittedSecrets() throws Exception {
    String source = Files.readString(Path.of("src/main/resources/application.properties"));
    String activeSource = source.lines()
        .map(String::trim)
        .filter(line -> !line.startsWith("#"))
        .reduce("", (left, right) -> left + right + "\n");

    assertTrue(activeSource.contains("spring.datasource.username=${SMARTLEARNING_DB_USERNAME:root}"));
    assertTrue(activeSource.contains("spring.datasource.password=${SMARTLEARNING_DB_PASSWORD:}"));
    assertTrue(activeSource.contains("jwt.secret=${SMARTLEARNING_JWT_SECRET:"));
    assertTrue(activeSource.contains("spring.mail.username=${SMARTLEARNING_MAIL_USERNAME:}"));
    assertTrue(activeSource.contains("spring.mail.password=${SMARTLEARNING_MAIL_PASSWORD:}"));
    assertTrue(activeSource.contains("mail.from=${SMARTLEARNING_MAIL_FROM:}"));

    assertFalse(activeSource.contains("spring.datasource.password=root"));
    assertFalse(activeSource.contains("spring.mail.password=dqnzafjnfgnldabh"));
    assertFalse(activeSource.contains("spring.mail.username=1771493589@qq.com"));
    assertFalse(activeSource.contains("jwt.secret=SmartLC-ChangeMe-To-A-Very-Long-Secret-Key-At-Least-64-Bytes"));
  }
}
