package dev.processplatform.integration.consumer.adapters.out.http;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

import io.vertx.core.net.PfxOptions;

/**
 * Certificado autoassinado para um nome, gerado pelo {@code keytool} do JDK e
 * usado como âncora de confiança do próprio teste.
 *
 * <p>
 * WHY: o gerador do Netty, que o {@code SelfSignedCertificate} do Vert.x usa,
 * não roda no JDK deste projeto. O {@code keytool} dispensa dependência nova
 * só para o teste.
 */
final class TestTlsCertificate {

  private static final String PASSWORD = "changeit";

  private final Path keystore;

  private TestTlsCertificate(Path keystore) {
    this.keystore = keystore;
  }

  static TestTlsCertificate issuedFor(String name)
      throws IOException, InterruptedException {
    Path keystore = Path.of("build", "tls-test",
        name + "-" + UUID.randomUUID() + ".p12");
    Files.createDirectories(keystore.getParent());
    Process process = new ProcessBuilder(keytool(), "-genkeypair", "-alias",
        "server", "-keyalg", "RSA", "-keysize", "2048", "-validity", "2",
        "-dname", "CN=" + name, "-ext", "san=dns:" + name, "-storetype",
        "PKCS12", "-keystore", keystore.toString(), "-storepass", PASSWORD,
        "-keypass", PASSWORD).redirectErrorStream(true).start();
    String output = new String(process.getInputStream().readAllBytes(),
        StandardCharsets.UTF_8);
    if (process.waitFor() != 0) {
      throw new IllegalStateException("keytool falhou: " + output);
    }
    return new TestTlsCertificate(keystore);
  }

  PfxOptions keyCertOptions() {
    return keystoreOptions();
  }

  PfxOptions trustOptions() {
    return keystoreOptions();
  }

  private PfxOptions keystoreOptions() {
    return new PfxOptions().setPath(keystore.toString())
        .setPassword(PASSWORD);
  }

  private static String keytool() {
    return Path.of(System.getProperty("java.home"), "bin", "keytool")
        .toString();
  }
}
