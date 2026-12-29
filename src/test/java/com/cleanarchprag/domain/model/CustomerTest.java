package com.cleanarchprag.domain.model;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class CustomerTest {

    @ParameterizedTest
    @CsvSource({",111", "' ',111", "Ana,", "Ana,' '"})
    void requiresNameAndCpf(String name, String cpf) {
        var address = new Address("Rua A", "Recife", "PE");
        assertThatThrownBy(() -> Customer.register(name, cpf, address))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
