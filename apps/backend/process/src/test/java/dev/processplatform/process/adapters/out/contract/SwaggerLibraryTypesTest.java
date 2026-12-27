package dev.processplatform.process.adapters.out.contract;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.TreeSet;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;

import io.quarkus.runtime.annotations.RegisterForReflection;
import io.swagger.models.Swagger;
import io.swagger.v3.core.util.Json;
import io.swagger.v3.oas.models.OpenAPI;

class SwaggerLibraryTypesTest {

  private static final List<Class<?>> ONE_OF_EACH_JAR = List.of(Swagger.class,
      io.swagger.util.Json.class, Json.class, OpenAPI.class);
  private static final Pattern READ_BY_REFLECTION = Pattern.compile(
      "io/swagger/(models/.+|jackson/mixin/.+"
          + "|v3/oas/models/(?!annotations/).+|v3/core/jackson/mixin/.+"
          + "|v3/core/jackson/[^/]+Serializer)\\.class");
  private static final Pattern ANONYMOUS = Pattern.compile(".*\\$\\d+\\.class");

  /** WHY: a versão nova da biblioteca pode trazer uma classe a mais. */
  @Test
  void declaresEveryClassThatTheLibraryReadsByReflection()
      throws IOException, URISyntaxException {
    TreeSet<String> expected = new TreeSet<>();
    for (Class<?> type : ONE_OF_EACH_JAR) {
      expected.addAll(readByReflectionIn(type));
    }

    assertEquals(expected, new TreeSet<>(Arrays.asList(SwaggerLibraryTypes.class
        .getAnnotation(RegisterForReflection.class).classNames())));
  }

  private static List<String> readByReflectionIn(Class<?> type)
      throws IOException, URISyntaxException {
    Path jar = Path.of(type.getProtectionDomain().getCodeSource().getLocation()
        .toURI());
    try (JarFile file = new JarFile(jar.toFile())) {
      return file.stream().map(JarEntry::getName)
          .filter(name -> READ_BY_REFLECTION.matcher(name).matches())
          .filter(name -> !ANONYMOUS.matcher(name).matches())
          .map(name -> name.replace(".class", "").replace('/', '.')).toList();
    }
  }
}
