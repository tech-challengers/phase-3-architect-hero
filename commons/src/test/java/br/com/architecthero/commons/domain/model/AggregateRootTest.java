package br.com.architecthero.commons.domain.model;

import br.com.architecthero.commons.domain.enums.AggregateType;
import br.com.architecthero.commons.domain.enums.EventOperation;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class AggregateRootTest {

    private record DummyEvent(
            UUID eventId,
            Instant occurredOn,
            String eventType,
            AggregateType aggregateType,
            String aggregateId,
            EventOperation operation
    ) implements DomainEvent {
    }

    private static class DummyAggregate extends AggregateRoot<UuidId> {
        DummyAggregate(UuidId id) {
            super(id);
        }

        void doSomething() {
            registerEvent(new DummyEvent(
                    UUID.randomUUID(),
                    Instant.now(),
                    "DUMMY_CREATED",
                    AggregateType.APPOINTMENT,
                    getId().toString(),
                    EventOperation.CREATED
            ));
        }
    }

    @Test
    void shouldCompareEntitiesByIdAndDrainDomainEvents() {
        UuidId id = UuidId.generate();
        DummyAggregate agg1 = new DummyAggregate(id);
        DummyAggregate agg2 = new DummyAggregate(id);
        DummyAggregate agg3 = new DummyAggregate(UuidId.generate());

        assertThat(agg1).isEqualTo(agg2);
        assertThat(agg1).isNotEqualTo(agg3);

        agg1.doSomething();
        assertThat(agg1.getDomainEvents()).hasSize(1);

        List<DomainEvent> pulled = agg1.pullDomainEvents();
        assertThat(pulled).hasSize(1);
        assertThat(agg1.getDomainEvents()).isEmpty();
    }
}
