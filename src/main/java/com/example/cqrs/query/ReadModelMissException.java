package com.example.cqrs.query;

/** The read model has not projected this entity yet. */
public class ReadModelMissException extends RuntimeException {

    public ReadModelMissException(String message) {
        super(message);
    }
}
