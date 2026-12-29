package com.cleanarchprag.application.port.out;

import com.cleanarchprag.domain.model.Address;

public interface AddressLookup {

    Address findByZipCode(String zipCode);
}
