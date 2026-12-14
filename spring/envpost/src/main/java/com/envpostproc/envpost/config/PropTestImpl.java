package com.envpostproc.envpost.config;

public class PropTestImpl implements PropTest{

    private final String message;

    public PropTestImpl(String message) {
        this.message = message;
    }

    @Override
    public String getMessage() {
        return String.format("[%s]",message);
    }
}
