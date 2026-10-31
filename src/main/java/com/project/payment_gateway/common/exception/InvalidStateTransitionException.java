package com.project.payment_gateway.common.exception;

import lombok.Getter;

@Getter
public class InvalidStateTransitionException extends RuntimeException {

    private final String currentState;
    private final String event;

    public InvalidStateTransitionException(String currentState, String event) {
        super("Invalid state transition: cannot apply event " + event + " while in state " + currentState);
        this.currentState = currentState;
        this.event = event;
    }
}
