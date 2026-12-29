package com.cleanarchprag.adapter.in.kafka;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;

import org.junit.jupiter.api.Test;

import com.cleanarchprag.application.port.in.ApplyCpfValidationUseCase;

class ValidatedCpfConsumerTest {

    private final ApplyCpfValidationUseCase validation = mock(ApplyCpfValidationUseCase.class);
    private final ValidatedCpfConsumer consumer = new ValidatedCpfConsumer(validation);

    @Test
    void passesOnlyIdCpfAndResultToInputPort() {
        consumer.receive(new CustomerMessage("1", "Old name", "111", "00000", false));

        verify(validation).apply("1", "111", false);
        verifyNoMoreInteractions(validation);
    }

    @Test
    void rejectsMissingResultBeforeCallingInputPort() {
        var message = new CustomerMessage("1", null, "111", null, null);

        assertThatThrownBy(() -> consumer.receive(message)).isInstanceOf(IllegalArgumentException.class);

        verifyNoInteractions(validation);
    }
}
