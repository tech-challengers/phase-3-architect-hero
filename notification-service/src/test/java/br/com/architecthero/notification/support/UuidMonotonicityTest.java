package br.com.architecthero.notification.support;

import br.com.architecthero.commons.domain.model.UuidGenerator;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;

/** O serviço depende do gerador do {@code commons} para ter identificadores monotônicos. */
class UuidMonotonicityTest {

    @Test
    void generatesVersion7IdsStrictlyIncreasingEvenWithinTheSameMillisecond() {
        List<UUID> ids = new ArrayList<>();
        for (int i = 0; i < 100_000; i++) {
            ids.add(UuidGenerator.generate());
        }
        UuidAssertions.assertAllVersion7(ids);
        UuidAssertions.assertStrictlyIncreasing(ids);
    }

    @Test
    void generatesUniqueIdsUnderConcurrency() throws Exception {
        int threads = 8;
        int perThread = 20_000;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        List<Future<List<UUID>>> futures = new ArrayList<>();
        for (int t = 0; t < threads; t++) {
            Callable<List<UUID>> task = () -> {
                List<UUID> local = new ArrayList<>();
                for (int i = 0; i < perThread; i++) {
                    local.add(UuidGenerator.generate());
                }
                return local;
            };
            futures.add(pool.submit(task));
        }
        Set<UUID> all = new HashSet<>();
        for (Future<List<UUID>> future : futures) {
            List<UUID> local = future.get();
            UuidAssertions.assertStrictlyIncreasing(local);
            all.addAll(local);
        }
        pool.shutdown();
        assertThat(all).hasSize(threads * perThread);
    }
}
