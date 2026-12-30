package dev.processplatform.assistance.adapters.in.rest;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Map;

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
 * Um token de acesso assinado e o emissor de mentira que publica a chave dele.
 *
 * <p>
 * WHY: o token e o endereço do emissor saem pela configuração, porque o perfil do
 * teste e o teste rodam em carregadores de classe diferentes.
 */
final class SignedAccessToken {

  static final String VALUE = "test.access-token";
  private static final String KEY_ID = "test-key";

  private SignedAccessToken() {
  }

  static Map<String, String> config() {
    try {
      RsaJsonWebKey key = RsaJwkGenerator.generateJwk(2048);
      key.setKeyId(KEY_ID);
      return Map.of(VALUE, sign(key), "quarkus.oidc.auth-server-url",
          publish(new JsonWebKeySet(key).toJson()));
    } catch (JoseException | IOException e) {
      throw new IllegalStateException(e);
    }
  }

  private static String publish(String keys) throws IOException {
    HttpServer server = HttpServer.create(
        new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
    server.createContext("/.well-known/jwks.json",
        exchange -> reply(exchange, keys));
    server.start();
    return "http://localhost:" + server.getAddress().getPort();
  }

  private static void reply(HttpExchange exchange, String body)
      throws IOException {
    byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
    exchange.getResponseHeaders().set("Content-Type", "application/json");
    exchange.sendResponseHeaders(200, bytes.length);
    exchange.getResponseBody().write(bytes);
    exchange.close();
  }

  private static String sign(RsaJsonWebKey key) throws JoseException {
    JwtClaims claims = new JwtClaims();
    claims.setIssuer("https://issuer.test/pool");
    claims.setSubject("sub-ana");
    claims.setIssuedAtToNow();
    claims.setExpirationTimeMinutesInTheFuture(30);
    claims.setClaim("client_id", "client-test");
    claims.setClaim("token_use", "access");
    JsonWebSignature signed = new JsonWebSignature();
    signed.setPayload(claims.toJson());
    signed.setKey(key.getPrivateKey());
    signed.setKeyIdHeaderValue(KEY_ID);
    signed.setAlgorithmHeaderValue(AlgorithmIdentifiers.RSA_USING_SHA256);
    return signed.getCompactSerialization();
  }
}
