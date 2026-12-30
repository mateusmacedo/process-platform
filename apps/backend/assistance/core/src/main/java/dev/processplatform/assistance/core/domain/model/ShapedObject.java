package dev.processplatform.assistance.core.domain.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Um objeto da resposta que já foi conferido contra a forma: cada leitura
 * conhece o tipo do campo.
 */
record ShapedObject(Map<?, ?> values) {

  String text(String name) {
    return (String) values.get(name);
  }

  boolean flag(String name) {
    return (Boolean) values.get(name);
  }

  ShapedObject object(String name) {
    return new ShapedObject((Map<?, ?>) values.get(name));
  }

  @SuppressWarnings("unchecked")
  Map<String, Object> map(String name) {
    return (Map<String, Object>) values.get(name);
  }

  List<String> texts(String name) {
    List<String> texts = new ArrayList<>();
    for (Object text : (List<?>) values.get(name)) {
      texts.add((String) text);
    }
    return texts;
  }

  List<ShapedObject> objects(String name) {
    List<ShapedObject> objects = new ArrayList<>();
    for (Object object : (List<?>) values.get(name)) {
      objects.add(new ShapedObject((Map<?, ?>) object));
    }
    return objects;
  }
}
