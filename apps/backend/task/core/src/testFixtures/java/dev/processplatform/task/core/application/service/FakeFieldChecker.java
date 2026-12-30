package dev.processplatform.task.core.application.service;

import dev.processplatform.process.graph.domain.model.FieldVerdict;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import dev.processplatform.task.core.domain.port.out.FieldChecker;
import io.smallrye.mutiny.Uni;

/** As respostas da API por campo; o campo sem resposta marcada é aceito. */
public class FakeFieldChecker implements FieldChecker {

  private final Map<String, Uni<FieldVerdict>> answers = new HashMap<>();
  private final List<Request> requests = new ArrayList<>();

  public FakeFieldChecker answer(String fieldId, FieldVerdict verdict) {
    answers.put(fieldId, Uni.createFrom().item(verdict));
    return this;
  }

  public FakeFieldChecker fail(String fieldId, RuntimeException failure) {
    answers.put(fieldId, Uni.createFrom().failure(failure));
    return this;
  }

  /** A API que nunca responde. */
  public FakeFieldChecker stall(String fieldId) {
    answers.put(fieldId, Uni.createFrom().nothing());
    return this;
  }

  public List<Request> requests() {
    return requests;
  }

  @Override
  public Uni<FieldVerdict> check(Request request) {
    requests.add(request);
    return answers.getOrDefault(request.field().fieldId(),
        Uni.createFrom().item(FieldVerdict.ACCEPTED));
  }
}
