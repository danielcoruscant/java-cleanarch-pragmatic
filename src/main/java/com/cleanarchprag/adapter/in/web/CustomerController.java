package com.cleanarchprag.adapter.in.web;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.cleanarchprag.application.port.in.CustomerNotFoundException;
import com.cleanarchprag.application.port.in.ManageCustomersUseCase;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/v1/customers")
class CustomerController {

    private final ManageCustomersUseCase customers;

    CustomerController(ManageCustomersUseCase customers) {
        this.customers = customers;
    }

    @GetMapping
    public List<CustomerResponse> getAllCustomers() {
        return customers.findAll().stream().map(CustomerResponse::from).toList();
    }

    @PostMapping
    public void createCustomer(@RequestBody @Valid CustomerRequest request) {
        customers.create(request.toDetails());
    }

    @GetMapping("/{id}")
    public CustomerResponse getCustomerById(@PathVariable String id) {
        return CustomerResponse.from(customers.findById(id));
    }

    @PutMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void updateCustomer(@PathVariable String id, @RequestBody @Valid CustomerRequest request) {
        customers.update(id, request.toDetails());
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteCustomer(@PathVariable String id) {
        customers.delete(id);
    }

    @ExceptionHandler(CustomerNotFoundException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    void customerNotFound() {
    }
}
