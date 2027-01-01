package dev.processplatform.inference.langchain4j;

import dev.langchain4j.http.client.HttpClient;
import dev.langchain4j.http.client.HttpClientBuilder;
import dev.langchain4j.http.client.HttpRequest;
import dev.langchain4j.http.client.SuccessfulHttpResponse;
import dev.langchain4j.http.client.sse.HttpStreamingEvent;
import dev.langchain4j.http.client.sse.ServerSentEventListener;
import dev.langchain4j.http.client.sse.ServerSentEventParser;
import io.smallrye.mutiny.Multi;
import java.time.Duration;
import java.util.concurrent.Flow;

/**
 * O cliente HTTP que encerra a transmissão no evento de falha, com o motivo.
 *
 * <p>
 * WHY: a biblioteca troca o evento de falha por um texto e perde o código do
 * erro, que só existe aqui.
 */
record WatchedHttpClient(HttpClient http) implements HttpClient {

  static HttpClientBuilder builder(HttpClientBuilder http) {
    return new Builder(http);
  }

  @Override
  public SuccessfulHttpResponse execute(HttpRequest request) {
    return http.execute(request);
  }

  @Override
  public void execute(HttpRequest request, ServerSentEventParser parser,
      ServerSentEventListener listener) {
    http.execute(request, parser, listener);
  }

  // WHY: o cliente serve a voltas simultâneas, e cada transmissão tem o seu
  // StreamWatch.
  @Override
  public Flow.Publisher<HttpStreamingEvent> stream(HttpRequest request,
      ServerSentEventParser parser) {
    return Multi.createFrom().deferred(() -> {
      StreamWatch watch = new StreamWatch();
      return Multi.createFrom()
          .publisher(http.stream(request, parser))
          .onItem()
          .invoke(watch::check);
    });
  }

  private record Builder(HttpClientBuilder http) implements HttpClientBuilder {

    @Override
    public Duration connectTimeout() {
      return http.connectTimeout();
    }

    @Override
    public HttpClientBuilder connectTimeout(Duration timeout) {
      http.connectTimeout(timeout);
      return this;
    }

    @Override
    public Duration readTimeout() {
      return http.readTimeout();
    }

    @Override
    public HttpClientBuilder readTimeout(Duration timeout) {
      http.readTimeout(timeout);
      return this;
    }

    @Override
    public HttpClient build() {
      return new WatchedHttpClient(http.build());
    }
  }
}
