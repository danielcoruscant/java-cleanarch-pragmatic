package com.cleanarchprag.adapter.out.feign;

import org.springframework.stereotype.Component;

import com.cleanarchprag.application.port.out.AddressLookup;
import com.cleanarchprag.domain.model.Address;

@Component
class FeignAddressLookup implements AddressLookup {

    private final FindAddressByZipCodeClient client;

    FeignAddressLookup(FindAddressByZipCodeClient client) {
        this.client = client;
    }

    @Override
    public Address findByZipCode(String zipCode) {
        var response = client.find(zipCode);
        if (response == null) {
            throw new IllegalStateException("Address service returned an empty response");
        }
        return new Address(response.street(), response.city(), response.state());
    }
}
