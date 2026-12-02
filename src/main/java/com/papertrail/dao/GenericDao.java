package com.papertrail.dao;

import com.papertrail.entity.BaseEntity;
import java.util.List;
import java.util.Optional;

/**
 * Generic data-access contract (generics + interfaces).
 *
 * <p>Every entity DAO implements this interface for the operations common to
 * all tables; each DAO then adds its own entity-specific queries. All SQL in
 * the application lives inside DAO classes — nothing outside this package
 * touches the database.
 *
 * @param <T>  the entity type (always a {@link BaseEntity} subclass)
 * @param <ID> the primary-key type
 */
public interface GenericDao<T extends BaseEntity, ID> {

    /**
     * Find one row by primary key.
     *
     * @param id the key
     * @return the entity, or empty when no such row exists
     */
    Optional<T> findById(ID id);

    /**
     * List every row in the table.
     *
     * @return all rows (possibly empty, never null)
     */
    List<T> findAll();

    /**
     * Count the rows in the table.
     *
     * @return row count
     */
    long count();

    /**
     * Delete one row by primary key.
     *
     * @param id the key
     */
    void deleteById(ID id);
}
