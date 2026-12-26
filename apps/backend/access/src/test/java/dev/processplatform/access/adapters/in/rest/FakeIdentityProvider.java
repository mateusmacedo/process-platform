package dev.processplatform.access.adapters.in.rest;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import org.jose4j.jwk.JsonWebKey;
import org.jose4j.jwk.JsonWebKeySet;
import org.jose4j.jwk.RsaJsonWebKey;
import org.jose4j.jwk.RsaJwkGenerator;
import org.jose4j.jws.AlgorithmIdentifiers;
import org.jose4j.jws.JsonWebSignature;
import org.jose4j.jwt.JwtClaims;
import org.jose4j.lang.JoseException;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

/**
 * Um provedor de identidade mínimo para o teste, com a chave e os dois
 * endereços que o serviço consulta: as chaves públicas (JWKS) e o perfil.
 * Emite tokens com os claims que o teste escolher, no formato de outro
 * provedor que não o Cognito.
 */
final class FakeIdentityProvider {

  static final String CLIENT_ID = "access-client";
  static final String MACHINE_CLIENT_ID = "run-machine";
  static final String SUBJECT = "sub-keycloak";

  static final String ISSUER = "https://idp.test/realm";

  private static final String KEY_ID = "test-key";
  private static final String SHARED_KEY_PROPERTY = "fake-idp.jwk";

  private FakeIdentityProvider() {
  }

  /**
   * WHY: o perfil de teste e a classe de teste podem ser carregados por
   * class loaders diferentes, então a chave é compartilhada pela propriedade
   * do sistema, e não por campo estático.
   */
  static synchronized RsaJsonWebKey signingKey() {
    try {
      String shared = System.getProperty(SHARED_KEY_PROPERTY);
      if (shared != null) {
        return (RsaJsonWebKey) JsonWebKey.Factory.newJwk(shared);
      }
      RsaJsonWebKey key = RsaJwkGenerator.generateJwk(2048);
      key.setKeyId(KEY_ID);
      System.setProperty(SHARED_KEY_PROPERTY,
          key.toJson(JsonWebKey.OutputControlLevel.INCLUDE_PRIVATE));
      return key;
    } catch (JoseException e) {
      throw new IllegalStateException(e);
    }
  }

  /** Sobe o servidor das chaves públicas e do perfil, e devolve o endereço. */
  static String serve() {
    try {
      HttpServer server = HttpServer.create(
          new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
      String jwks = new JsonWebKeySet(signingKey()).toJson();
      server.createContext("/.well-known/jwks.json",
          exchange -> reply(exchange, jwks));
      server.createContext("/userinfo", exchange -> reply(exchange,
          "{\"sub\":\"" + SUBJECT
              + "\",\"name\":\"Keycloak User\",\"email\":\"user@example.com\"}"));
      server.start();
      Runtime.getRuntime().addShutdownHook(new Thread(() -> server.stop(0)));
      return "http://localhost:" + server.getAddress().getPort();
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  /** Um token válido, com os claims do formato do Keycloak. */
  static JwtClaims validClaims(List<String> groups) {
    JwtClaims claims = new JwtClaims();
    claims.setIssuer(ISSUER);
    claims.setSubject(SUBJECT);
    claims.setIssuedAtToNow();
    claims.setExpirationTimeMinutesInTheFuture(10);
    claims.setClaim("azp", CLIENT_ID);
    claims.setClaim("typ", "Bearer");
    claims.setClaim("realm_access", Map.of("roles", groups));
    return claims;
  }

  static String sign(JwtClaims claims) {
    return sign(claims, signingKey());
  }

  static String signWithAnotherKey(JwtClaims claims) {
    try {
      RsaJsonWebKey other = RsaJwkGenerator.generateJwk(2048);
      other.setKeyId(KEY_ID);
      return sign(claims, other);
    } catch (JoseException e) {
      throw new IllegalStateException(e);
    }
  }

  private static String sign(JwtClaims claims, RsaJsonWebKey key) {
    JsonWebSignature jws = new JsonWebSignature();
    jws.setPayload(claims.toJson());
    jws.setKey(key.getPrivateKey());
    jws.setKeyIdHeaderValue(KEY_ID);
    jws.setAlgorithmHeaderValue(AlgorithmIdentifiers.RSA_USING_SHA256);
    try {
      return jws.getCompactSerialization();
    } catch (JoseException e) {
      throw new IllegalStateException(e);
    }
  }

  private static void reply(HttpExchange exchange, String json)
      throws IOException {
    byte[] body = json.getBytes(StandardCharsets.UTF_8);
    exchange.getResponseHeaders().add("Content-Type", "application/json");
    exchange.sendResponseHeaders(200, body.length);
    exchange.getResponseBody().write(body);
    exchange.close();
  }
}
