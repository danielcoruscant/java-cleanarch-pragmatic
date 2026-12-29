package com.cleanarchprag.configuration;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.cleanarchprag.application.port.in.ApplyCpfValidationUseCase;
import com.cleanarchprag.application.port.in.ManageCustomersUseCase;
import com.cleanarchprag.application.port.out.AddressLookup;
import com.cleanarchprag.application.port.out.CpfValidationPublisher;
import com.cleanarchprag.application.port.out.CustomerRepository;
import com.cleanarchprag.application.usecase.ApplyCpfValidation;
import com.cleanarchprag.application.usecase.CustomerService;

@Configuration(proxyBeanMethods = false)
class CustomerConfig {

    @Bean
    ManageCustomersUseCase customerService(CustomerRepository customers, AddressLookup addresses,
            CpfValidationPublisher cpfValidation) {
        return new CustomerService(customers, addresses, cpfValidation);
    }

    @Bean
    ApplyCpfValidationUseCase applyCpfValidation(CustomerRepository customers) {
        return new ApplyCpfValidation(customers);
    }
}
