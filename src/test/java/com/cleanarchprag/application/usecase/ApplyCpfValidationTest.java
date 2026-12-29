package com.cleanarchprag.application.usecase;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.cleanarchprag.application.port.in.ApplyCpfValidationUseCase;
import com.cleanarchprag.application.port.out.CustomerRepository;

class ApplyCpfValidationTest {

    private final CustomerRepository customers = mock(CustomerRepository.class);
    private final ApplyCpfValidationUseCase validation = new ApplyCpfValidation(customers);

    @Test
    void appliesNegativeResultWithoutReplacingCustomer() {
        validation.apply("1", "111", false);

        verify(customers).updateCpfValidationIfCurrent("1", "111", false);
        verifyNoMoreInteractions(customers);
    }

    @ParameterizedTest
    @CsvSource({",111", "' ',111", "1,", "1,' '"})
    void rejectsMissingIdOrCpf(String id, String cpf) {
        assertThatThrownBy(() -> validation.apply(id, cpf, true)).isInstanceOf(IllegalArgumentException.class);

        verifyNoInteractions(customers);
    }
}
