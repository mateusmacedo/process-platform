package dev.processplatform.task.core.domain.model;

import java.util.Arrays;
import java.util.Objects;

/** O conteúdo de um arquivo do formulário, comparado pelos bytes. */
public record FileContent(byte[] bytes) {

  public FileContent {
    Objects.requireNonNull(bytes, "bytes");
    bytes = bytes.clone();
  }

  @Override
  public byte[] bytes() {
    return bytes.clone();
  }

  public int size() {
    return bytes.length;
  }

  @Override
  public boolean equals(Object other) {
    return other instanceof FileContent(byte[] otherBytes)
        && Arrays.equals(bytes, otherBytes);
  }

  @Override
  public int hashCode() {
    return Arrays.hashCode(bytes);
  }

  /** WHY: sem os bytes, que chegam a 500 KB e são o arquivo da pessoa. */
  @Override
  public String toString() {
    return "FileContent[size=" + bytes.length + "]";
  }
}
