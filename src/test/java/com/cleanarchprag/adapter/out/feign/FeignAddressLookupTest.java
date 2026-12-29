package com.cleanarchprag.adapter.out.feign;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

import org.junit.jupiter.api.Test;

class FeignAddressLookupTest {

    @Test
    void rejectsEmptyAddressResponse() {
        var lookup = new FeignAddressLookup(mock(FindAddressByZipCodeClient.class));

        assertThatThrownBy(() -> lookup.findByZipCode("50000")).isInstanceOf(IllegalStateException.class);
    }
}
