package dev.processplatform.integration.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.Base64;

import org.junit.jupiter.api.Test;

class WebhookSignatureTest {

  private static final String SECRET = "whsec_MfKQ9r8GKYqrTwjUPD8ILPZIo2LaLaSw";
  private static final String MESSAGE_ID = "msg_p5jXN8AQM9LWM0D4loKWxJek";
  private static final long TIMESTAMP = 1614265330L;
  private static final String PAYLOAD = "{\"test\": 2432232314}";

  @Test
  void matchesTheStandardWebhooksVector() {
    assertEquals("v1,g0hM9SsE+OTPJTGt/tmIKtSyZlE3uFJELVlNIOLJ1OE=",
        WebhookSignature.sign(WebhookSecret.parse(SECRET), MESSAGE_ID,
            TIMESTAMP, PAYLOAD));
  }

  @Test
  void matchesAnHmacComputedByHandFromTheRfc2104Construction()
      throws Exception {
    byte[] key = Base64.getDecoder()
        .decode(SECRET.substring("whsec_".length()));
    byte[] expected = handComputedHmac(key,
        (MESSAGE_ID + "." + TIMESTAMP + "." + PAYLOAD)
            .getBytes(StandardCharsets.UTF_8));

    String header = WebhookSignature.sign(WebhookSecret.parse(SECRET),
        MESSAGE_ID, TIMESTAMP, PAYLOAD);

    assertTrue(header.startsWith("v1,"));
    byte[] received = Base64.getDecoder().decode(header.substring(3));
    assertTrue(MessageDigest.isEqual(expected, received));
  }

  @Test
  void changesWhenAnySignedPartChanges() {
    WebhookSecret secret = WebhookSecret.parse(SECRET);
    String original = WebhookSignature.sign(secret, MESSAGE_ID, TIMESTAMP,
        PAYLOAD);

    assertNotEquals(original, WebhookSignature.sign(secret, "msg_outro",
        TIMESTAMP, PAYLOAD));
    assertNotEquals(original, WebhookSignature.sign(secret, MESSAGE_ID,
        TIMESTAMP + 1, PAYLOAD));
    assertNotEquals(original, WebhookSignature.sign(secret, MESSAGE_ID,
        TIMESTAMP, PAYLOAD + " "));
  }

  /** HMAC-SHA256 pela construção do RFC 2104, sem a classe javax.crypto.Mac. */
  private static byte[] handComputedHmac(byte[] key, byte[] message)
      throws Exception {
    int blockSize = 64;
    MessageDigest sha = MessageDigest.getInstance("SHA-256");
    byte[] shortKey = key.length > blockSize ? sha.digest(key) : key;
    byte[] padded = Arrays.copyOf(shortKey, blockSize);
    byte[] inner = new byte[blockSize];
    byte[] outer = new byte[blockSize];
    for (int index = 0; index < blockSize; index++) {
      inner[index] = (byte) (padded[index] ^ 0x36);
      outer[index] = (byte) (padded[index] ^ 0x5c);
    }
    sha.update(inner);
    sha.update(message);
    byte[] innerHash = sha.digest();
    sha.update(outer);
    return sha.digest(innerHash);
  }
}
