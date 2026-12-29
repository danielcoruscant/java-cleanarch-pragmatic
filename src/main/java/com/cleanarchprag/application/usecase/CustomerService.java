package com.cleanarchprag.application.usecase;

import java.util.List;

import com.cleanarchprag.application.port.in.CustomerDetails;
import com.cleanarchprag.application.port.in.CustomerNotFoundException;
import com.cleanarchprag.application.port.in.ManageCustomersUseCase;
import com.cleanarchprag.application.port.out.AddressLookup;
import com.cleanarchprag.application.port.out.CpfValidationPublisher;
import com.cleanarchprag.application.port.out.CustomerRepository;
import com.cleanarchprag.domain.model.Customer;

public class CustomerService implements ManageCustomersUseCase {

    private final CustomerRepository customers;
    private final AddressLookup addresses;
    private final CpfValidationPublisher cpfValidation;

    public CustomerService(CustomerRepository customers, AddressLookup addresses, CpfValidationPublisher cpfValidation) {
        this.customers = customers;
        this.addresses = addresses;
        this.cpfValidation = cpfValidation;
    }

    @Override
    public List<Customer> findAll() {
        return customers.findAll();
    }

    @Override
    public Customer findById(String id) {
        return customers.findById(id).orElseThrow(() -> new CustomerNotFoundException(id));
    }

    @Override
    public void create(CustomerDetails details) {
        var address = addresses.findByZipCode(details.zipCode());
        var customer = Customer.register(details.name(), details.cpf(), address);
        var saved = customers.insert(customer);
        cpfValidation.requestValidation(saved);
    }

    @Override
    public void update(String id, CustomerDetails details) {
        var current = findById(id);
        var address = addresses.findByZipCode(details.zipCode());
        var changed = current.changeDetails(details.name(), details.cpf(), address);
        if (!customers.replace(changed)) {
            throw new CustomerNotFoundException(id);
        }
        cpfValidation.requestValidation(changed);
    }

    @Override
    public void delete(String id) {
        if (!customers.deleteById(id)) {
            throw new CustomerNotFoundException(id);
        }
    }
}
