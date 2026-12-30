package dev.processplatform.process.graph.domain.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * A referência de um arquivo que o {@code task} guarda (ADR 0053): o valor do
 * campo de arquivo nos dados da execução.
 *
 * <p>
 * NOTE: {@code taskId} é a tarefa em que o arquivo foi enviado, que pode ser
 * de outra execução depois de uma migração. As expressões leem só o
 * {@code name}.
 */
public record FileReference(String fileId, String taskId, String name,
    String mediaType, int size) {

  private static final String FILE_ID_KEY = "fileId";
  private static final String TASK_ID_KEY = "taskId";
  private static final String NAME_KEY = "name";
  private static final String MEDIA_TYPE_KEY = "mediaType";
  private static final String SIZE_KEY = "size";
  private static final Set<String> MEMBERS = Set.of(FILE_ID_KEY, TASK_ID_KEY,
      NAME_KEY,
      MEDIA_TYPE_KEY, SIZE_KEY);

  /** A referência que o valor descreve; vazia quando ele não é uma. */
  public static Optional<FileReference> of(Object value) {
    if (!(value instanceof Map<?, ?> members)
        || !members.keySet().equals(MEMBERS)) {
      return Optional.empty();
    }
    boolean named = isText(members.get(FILE_ID_KEY))
        && isText(members.get(TASK_ID_KEY)) && isText(members.get(NAME_KEY))
        && isText(members.get(MEDIA_TYPE_KEY));
    if (!named || !(members.get(SIZE_KEY) instanceof Number size)
        || !isSize(size.doubleValue())) {
      return Optional.empty();
    }
    return Optional.of(new FileReference((String) members.get(FILE_ID_KEY),
        (String) members.get(TASK_ID_KEY), (String) members.get(NAME_KEY),
        (String) members.get(MEDIA_TYPE_KEY), size.intValue()));
  }

  /** O valor como fica nos dados da execução e nos eventos. */
  public Map<String, Object> toValue() {
    Map<String, Object> members = new LinkedHashMap<>();
    members.put(FILE_ID_KEY, fileId);
    members.put(TASK_ID_KEY, taskId);
    members.put(NAME_KEY, name);
    members.put(MEDIA_TYPE_KEY, mediaType);
    members.put(SIZE_KEY, size);
    return Collections.unmodifiableMap(members);
  }

  /**
   * O valor como as expressões o leem: o nome no lugar da referência, também
   * na lista que o "para cada" monta e na célula de um grupo, e os demais
   * valores como são.
   */
  static Object asRead(Object value) {
    if (value instanceof List<?> items) {
      List<Object> read = new ArrayList<>();
      for (Object item : items) {
        read.add(asRead(item));
      }
      return Collections.unmodifiableList(read);
    }
    Optional<FileReference> file = of(value);
    if (file.isPresent()) {
      return file.get().name();
    }
    return value instanceof Map<?, ?> members ? membersAsRead(members) : value;
  }

  private static Map<Object, Object> membersAsRead(Map<?, ?> members) {
    Map<Object, Object> read = new LinkedHashMap<>();
    members.forEach((key, member) -> read.put(key, asRead(member)));
    return Collections.unmodifiableMap(read);
  }

  private static boolean isText(Object value) {
    return value instanceof String text && !text.isBlank();
  }

  private static boolean isSize(double size) {
    return size >= 1 && size <= FileRules.MAX_BYTES && size == Math.rint(size);
  }
}
