package dev.processplatform.access.adapters.in.rest;

import org.jboss.resteasy.reactive.server.ServerResponseFilter;

import jakarta.ws.rs.container.ContainerResponseContext;

public class RevisionTag {

  @ServerResponseFilter
  public void tag(ContainerResponseContext response) {
    if (response.getEntity() instanceof Revised revised) {
      response.getHeaders().putSingle(IfMatch.ETAG,
          IfMatch.toEtag(revised.revision()));
    }
  }
}
