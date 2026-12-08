package br.com.architecthero.commons.domain.model;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class UuidGeneratorTest {

    @Test
    void generatesMonotonicallyIncreasingUuidVersion7Values() {
        List<UUID> generated = new ArrayList<>();
        for (int index = 0; index < 10_000; index++) {
            generated.add(UuidGenerator.generate());
        }

        assertThat(generated)
                .allSatisfy(id -> {
                    assertThat(id.version()).isEqualTo(7);
                    assertThat(id.variant()).isEqualTo(2);
                })
                .isSortedAccordingTo((left, right) -> left.toString().compareTo(right.toString()));
    }
}
