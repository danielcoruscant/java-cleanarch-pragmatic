package com.cleanarchprag.adapter.out.mongodb;

import static org.springframework.data.mongodb.core.query.Criteria.where;
import static org.springframework.data.mongodb.core.query.Query.query;

import java.util.List;
import java.util.Optional;

import org.springframework.data.mongodb.core.MongoOperations;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Repository;

import com.cleanarchprag.application.port.out.CustomerRepository;
import com.cleanarchprag.domain.model.Customer;

@Repository
class MongoCustomerRepository implements CustomerRepository {

    private final MongoOperations mongo;

    MongoCustomerRepository(MongoOperations mongo) {
        this.mongo = mongo;
    }

    @Override
    public Customer insert(Customer customer) {
        return mongo.insert(CustomerEntity.from(customer)).toDomain();
    }

    @Override
    public Optional<Customer> findById(String id) {
        return Optional.ofNullable(mongo.findById(id, CustomerEntity.class)).map(CustomerEntity::toDomain);
    }

    @Override
    public List<Customer> findAll() {
        return mongo.findAll(CustomerEntity.class).stream().map(CustomerEntity::toDomain).toList();
    }

    @Override
    public boolean replace(Customer customer) {
        var byId = query(where("id").is(customer.id()));
        return mongo.replace(byId, CustomerEntity.from(customer)).getMatchedCount() == 1;
    }

    @Override
    public boolean deleteById(String id) {
        return mongo.remove(query(where("id").is(id)), CustomerEntity.class).getDeletedCount() == 1;
    }

    @Override
    public void updateCpfValidationIfCurrent(String id, String cpf, boolean valid) {
        var currentCpf = query(where("id").is(id).and("cpf").is(cpf));
        mongo.updateFirst(currentCpf, Update.update("isValidCpf", valid), CustomerEntity.class);
    }
}
