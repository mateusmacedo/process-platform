package dev.processplatform.task.core.application.service;

import java.util.HashMap;
import java.util.Map;

import dev.processplatform.task.core.domain.model.FileLocation;
import dev.processplatform.task.core.domain.port.out.TaskFileContents;
import io.smallrye.mutiny.Uni;

/** O conteúdo dos arquivos em memória, com o que foi mantido. */
public class FakeTaskFileContents implements TaskFileContents {

  private final Map<FileLocation, byte[]> stored = new HashMap<>();
  private final Map<String, Boolean> kept = new HashMap<>();
  private RuntimeException releaseFailure;

  public void clear() {
    stored.clear();
    kept.clear();
    releaseFailure = null;
  }

  public void failReleasing(RuntimeException failure) {
    releaseFailure = failure;
  }

  /** {@code true} mantido, {@code false} provisório, nulo sem conteúdo. */
  public Boolean isKept(String fileId) {
    return kept.get(fileId);
  }

  public int size() {
    return stored.size();
  }

  @Override
  public Uni<Void> store(FileLocation location, byte[] content) {
    return run(() -> {
      if (stored.putIfAbsent(location, content.clone()) == null) {
        kept.put(location.fileId(), false);
      }
    });
  }

  @Override
  public Uni<Void> keep(FileLocation location) {
    return run(() -> kept.put(location.fileId(), true));
  }

  @Override
  public Uni<Void> release(FileLocation location) {
    return run(() -> {
      if (releaseFailure != null) {
        throw releaseFailure;
      }
      kept.put(location.fileId(), false);
    });
  }

  @Override
  public Uni<byte[]> read(FileLocation location) {
    return Uni.createFrom().item(() -> stored.get(location).clone());
  }

  private static Uni<Void> run(Runnable action) {
    return Uni.createFrom().item(() -> {
      action.run();
      return null;
    }).replaceWithVoid();
  }
}
