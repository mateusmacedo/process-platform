package dev.processplatform.inference.langchain4j;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Um fornecedor de mentira sobre o soquete, para o que o servidor HTTP do JDK
 * não mostra: a conexão fechada pelo cliente e o corpo cortado.
 */
final class RawProvider implements AutoCloseable {

  enum Ending {
    /** Fica calado até o cliente fechar a conexão. */
    HOLD,
    /** Derruba a conexão depois do que escreveu. */
    DROP
  }

  private static final Pattern CONTENT_LENGTH = Pattern
      .compile("(?i)content-length:\\s*(\\d+)");

  private final ServerSocket server;
  private final String[] events;
  private final Ending ending;
  private final AtomicInteger requests = new AtomicInteger();
  private final CountDownLatch arrived = new CountDownLatch(1);
  private final CountDownLatch closedByClient = new CountDownLatch(1);
  private volatile Socket current;

  /** Sem eventos, nem o cabeçalho da resposta é escrito. */
  RawProvider(Ending ending, String... events) {
    this.ending = ending;
    this.events = events.clone();
    try {
      server = new ServerSocket(0, 10, InetAddress.getByName("localhost"));
    } catch (IOException cause) {
      throw new UncheckedIOException(cause);
    }
    Thread.ofPlatform().daemon().start(this::serve);
  }

  private void serve() {
    while (!server.isClosed()) {
      try (Socket socket = server.accept()) {
        current = socket;
        readRequest(socket.getInputStream());
        requests.incrementAndGet();
        arrived.countDown();
        answer(socket);
      } catch (IOException gone) {
        closedByClient.countDown();
      }
    }
  }

  private void answer(Socket socket) throws IOException {
    OutputStream out = socket.getOutputStream();
    if (events.length > 0) {
      write(out, """
          HTTP/1.1 200 OK\r
          Content-Type: text/event-stream\r
          Transfer-Encoding: chunked\r
          \r
          """);
      for (String event : events) {
        int size = event.getBytes(StandardCharsets.UTF_8).length;
        write(out, Integer.toHexString(size) + "\r\n" + event + "\r\n");
      }
    }
    if (ending == Ending.HOLD) {
      socket.getInputStream().transferTo(OutputStream.nullOutputStream());
      closedByClient.countDown();
    }
  }

  private static void write(OutputStream out, String text) throws IOException {
    out.write(text.getBytes(StandardCharsets.UTF_8));
    out.flush();
  }

  private static void readRequest(InputStream in) throws IOException {
    ByteArrayOutputStream head = new ByteArrayOutputStream();
    while (!head.toString(StandardCharsets.ISO_8859_1).endsWith("\r\n\r\n")) {
      int next = in.read();
      if (next < 0) {
        throw new IOException("pedido incompleto");
      }
      head.write(next);
    }
    Matcher length = CONTENT_LENGTH
        .matcher(head.toString(StandardCharsets.ISO_8859_1));
    if (length.find()) {
      in.readNBytes(Integer.parseInt(length.group(1)));
    }
  }

  URI endpoint() {
    return URI.create("http://localhost:" + server.getLocalPort() + "/v1");
  }

  int requests() {
    return requests.get();
  }

  boolean awaitRequest(long millis) throws InterruptedException {
    return arrived.await(millis, TimeUnit.MILLISECONDS);
  }

  boolean awaitCloseByClient(long millis) throws InterruptedException {
    return closedByClient.await(millis, TimeUnit.MILLISECONDS);
  }

  @Override
  public void close() throws IOException {
    server.close();
    Socket open = current;
    if (open != null) {
      open.close();
    }
  }
}
