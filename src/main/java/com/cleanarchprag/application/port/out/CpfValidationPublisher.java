package com.cleanarchprag.application.port.out;

import com.cleanarchprag.domain.model.Customer;

public interface CpfValidationPublisher {

    void requestValidation(Customer customer);
}
