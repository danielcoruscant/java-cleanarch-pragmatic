package com.cleanarchprag.application.port.in;

import java.util.List;

import com.cleanarchprag.domain.model.Customer;

public interface ManageCustomersUseCase {

    List<Customer> findAll();

    Customer findById(String id);

    void create(CustomerDetails details);

    void update(String id, CustomerDetails details);

    void delete(String id);
}
