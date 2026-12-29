package com.cleanarchprag.application.port.out;

import java.util.List;
import java.util.Optional;

import com.cleanarchprag.domain.model.Customer;

public interface CustomerRepository {

    Customer insert(Customer customer);

    Optional<Customer> findById(String id);

    List<Customer> findAll();

    boolean replace(Customer customer);

    boolean deleteById(String id);

    void updateCpfValidationIfCurrent(String id, String cpf, boolean valid);
}
