package dev.processplatform.rest.errors;

import org.jboss.resteasy.reactive.server.ServerResponseFilter;
import org.jboss.resteasy.reactive.server.core.CurrentRequestManager;
import org.jboss.resteasy.reactive.server.core.ResteasyReactiveRequestContext;
import org.jboss.resteasy.reactive.server.mapping.RuntimeResource;
import org.jboss.resteasy.reactive.server.mapping.URITemplate;

import io.vertx.ext.web.RoutingContext;

/**
 * Guarda o modelo da rota que atendeu o pedido, para a linha do log de acesso:
 * {@code /workspaces/{id}}, e não o caminho com os valores. O pedido que nenhuma
 * rota atende, ou que a autenticação recusa antes dela, fica com
 * {@value #UNMATCHED}, como no BFF.
 */
public class RequestRoutes {

  static final String KEY = "route";
  static final String UNMATCHED = "unmatched";

  /**
   * WHY: a rota casada só existe no pedido corrente do RESTEasy Reactive; o
   * contexto que o filtro receberia por parâmetro é um invólucro sem ela.
   */
  @ServerResponseFilter
  public void remember() {
    ResteasyReactiveRequestContext exchange = CurrentRequestManager.get();
    exchange.unwrap(RoutingContext.class).put(KEY, current());
  }

  /** O modelo da rota que atende o pedido em curso. */
  static String current() {
    return templateOf(CurrentRequestManager.get().getTarget());
  }

  private static String templateOf(RuntimeResource resource) {
    if (resource == null) {
      return UNMATCHED;
    }
    return joined(textOf(resource.getClassPath()),
        textOf(resource.getPath()));
  }

  private static String textOf(URITemplate path) {
    return path == null ? "" : path.template;
  }

  /** Junta os dois trechos sem barra repetida nem barra no fim. */
  static String joined(String classPath, String methodPath) {
    String route = ("/" + classPath + "/" + methodPath)
        .replaceAll("/{2,}", "/");
    if (route.length() > 1 && route.endsWith("/")) {
      return route.substring(0, route.length() - 1);
    }
    return route;
  }
}
