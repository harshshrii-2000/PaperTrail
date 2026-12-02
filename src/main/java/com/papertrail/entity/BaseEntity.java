package com.papertrail.entity;

/**
 * Superclass for all PaperTrail entities (inheritance).
 *
 * <p>Every persisted row carries a surrogate {@code BIGINT} primary key.
 * Subclasses add their own columns. Keeping the identifier handling in one
 * place means the generic DAO layer ({@link com.papertrail.dao.GenericDao})
 * can work with <em>any</em> entity through this common type.
 */
public abstract class BaseEntity {

    /** Surrogate primary key (BIGINT AUTO_INCREMENT). */
    protected Long id;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }
}
