package br.com.architecthero.notification.infrastructure.security;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class HmacResponseTokenAdapterTest {

    private final UUID id = UUID.randomUUID();

    @Test
    void sameIdAndSecretGiveTheSameToken() {
        assertThat(new HmacResponseTokenAdapter("segredo").generate(id))
                .isEqualTo(new HmacResponseTokenAdapter("segredo").generate(id));
    }

    @Test
    void tokenChangesWithTheSecret() {
        assertThat(new HmacResponseTokenAdapter("segredo-a").generate(id))
                .isNotEqualTo(new HmacResponseTokenAdapter("segredo-b").generate(id));
    }

    @Test
    void tokenChangesWithTheId() {
        HmacResponseTokenAdapter adapter = new HmacResponseTokenAdapter("segredo");
        assertThat(adapter.generate(id)).isNotEqualTo(adapter.generate(UUID.randomUUID()));
    }

    @Test
    void acceptsTheGeneratedTokenAndRefusesAlteredOnes() {
        HmacResponseTokenAdapter adapter = new HmacResponseTokenAdapter("segredo");
        String token = adapter.generate(id);

        assertThat(adapter.isValid(id, token)).isTrue();
        assertThat(adapter.isValid(id, token.substring(0, token.length() - 1) + "x")).isFalse();
        assertThat(adapter.isValid(id, token + "a")).isFalse();
        assertThat(adapter.isValid(id, "")).isFalse();
        assertThat(adapter.isValid(id, null)).isFalse();
        assertThat(adapter.isValid(UUID.randomUUID(), token)).isFalse();
        assertThat(new HmacResponseTokenAdapter("outro").isValid(id, token)).isFalse();
    }

    @Test
    void tokenIsSafeForUrls() {
        assertThat(new HmacResponseTokenAdapter("segredo").generate(id)).matches("[A-Za-z0-9_-]+");
    }

    @Test
    void blankSecretIsRejected() {
        assertThatThrownBy(() -> new HmacResponseTokenAdapter(" ")).isInstanceOf(IllegalArgumentException.class);
    }
}
