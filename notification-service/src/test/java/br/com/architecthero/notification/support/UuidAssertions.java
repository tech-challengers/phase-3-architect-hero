package br.com.architecthero.notification.support;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

public final class UuidAssertions {

    private UuidAssertions() {
    }

    /** Todos são UUID versão 7 (ordenados por tempo), variante RFC 4122. */
    public static void assertAllVersion7(List<UUID> ids) {
        assertThat(ids).isNotEmpty();
        for (UUID id : ids) {
            assertThat(id.version()).as("versão de %s", id).isEqualTo(7);
            assertThat(id.variant()).as("variante de %s", id).isEqualTo(2);
        }
    }

    /**
     * Estritamente crescentes na ordem informada. Compara o texto em hexadecimal, que equivale à ordem
     * byte a byte sem sinal usada pelo tipo {@code uuid} do PostgreSQL ({@link UUID#compareTo} usaria sinal).
     */
    public static void assertStrictlyIncreasing(List<UUID> ids) {
        for (int i = 1; i < ids.size(); i++) {
            assertThat(ids.get(i).toString())
                    .as("id %d (%s) deve ser maior que o anterior (%s)", i, ids.get(i), ids.get(i - 1))
                    .isGreaterThan(ids.get(i - 1).toString());
        }
    }
}
