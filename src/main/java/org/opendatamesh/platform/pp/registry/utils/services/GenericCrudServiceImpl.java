package org.opendatamesh.platform.pp.registry.utils.services;

import org.opendatamesh.platform.pp.registry.exceptions.NotFoundException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.opendatamesh.platform.pp.registry.utils.repositories.PagingAndSortingAndSpecificationExecutorRepository;
import org.opendatamesh.platform.pp.registry.utils.repositories.UniqueConstraintViolations;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.Serializable;
import java.util.function.Function;

public abstract class GenericCrudServiceImpl<T, ID extends Serializable> implements GenericCrudService<T, ID> {
    @Autowired
    private TransactionTemplate transactionTemplate;

    protected GenericCrudServiceImpl() {

    }

    //READ METHODS

    @Override
    public  Page<T> findAll(Pageable pageable) {
        return getRepository().findAll(pageable);
    }

    @Override
    public  T findOne(ID identifier) {

        T result = findById(identifier);
        if (result == null) {
            throw new NotFoundException("Resource with id=" + identifier + " not found");
        }
        afterFindOne(result, identifier);
        return result;
    }

    private T findById(ID identifier) {
        return getRepository().findById(identifier).orElse(null);
    }

    protected void afterFindOne(T foundObject, ID identifier) {

    }

    @Override
    public  void checkExistenceOrThrow(ID identifier) {
        if (!exists(identifier)) {
            throw new NotFoundException("Resource with id=" + identifier + " not found");
        }
    }

    //CREATE METHODS

    @Override
    public  T create(T objectToCreate) {
        T result = UniqueConstraintViolations.translate(() -> transactionTemplate.execute(status -> {
            validate(objectToCreate);
            clearIdentifiers(objectToCreate);
            reconcile(objectToCreate);
            beforeCreation(objectToCreate);
            T r = getRepository().save(objectToCreate);
            afterCreation(objectToCreate, r);
            return r;
        }));
        afterCreationCommit(result);
        return result;
    }

    /**
     * Clears the identifier of the object to create (and the identifiers of its cascaded children).
     * <p>
     * A create must always insert a new row: identifiers coming from the client (e.g. copied by the mapper
     * from the request body) would otherwise make {@code save()} merge onto an existing row, or fail when no
     * row with that identifier exists.
     */
    protected abstract void clearIdentifiers(T objectToCreate);

    protected void afterCreationCommit(T createdEntity) {

    }

    protected void afterCreation(T objectToCreate, T result) {

    }

    protected void beforeCreation(T objectToCreate) {

    }

    //UPDATE METHODS

    @Override
    public  T overwrite(ID identifier, T objectToOverwrite) {
        T overwrittenObject = UniqueConstraintViolations.translate(() -> transactionTemplate.execute(status -> {
            validate(objectToOverwrite);
            checkExistenceOrThrow(identifier);
            reconcile(objectToOverwrite);
            beforeOverwrite(objectToOverwrite);
            T result = getRepository().save(objectToOverwrite);
            afterOverWrite(objectToOverwrite, result);
            return result;
        }));
        afterOverwriteCommit(overwrittenObject);
        return overwrittenObject;
    }

    protected void afterOverwriteCommit(T overwrittenObject) {

    }

    protected void beforeOverwrite(T objectToOverwrite) {

    }

    protected void afterOverWrite(T objectToOverwrite, T result) {

    }

    //DELETE METHODS

    @Override
    public  void delete(ID identifier) {
        transactionTemplate.executeWithoutResult(status -> {
            checkExistenceOrThrow(identifier);
            beforeDelete(identifier);
            getRepository().deleteById(identifier);
            afterDelete(identifier);
        });
    }

    @Override
    public  <R> R deleteReturning(ID identifier, Function<T, R> mapper) {
        T entity = findOne(identifier);
        R resource = mapper.apply(entity);
        delete(identifier);
        afterDeleteCommit(entity);
        return resource;
    }

    protected void afterDeleteCommit(T entity) {

    }

    protected void afterDelete(ID identifier) {

    }

    protected void beforeDelete(ID identifier) {

    }

    //UTILS

    protected boolean exists(ID identifier) {
        return getRepository().existsById(identifier);
    }

    protected abstract PagingAndSortingAndSpecificationExecutorRepository<T, ID> getRepository();

    protected abstract void validate(T objectToValidate);

    protected abstract void reconcile(T objectToReconcile);
}
