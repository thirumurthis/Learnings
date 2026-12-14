package com.envpostproc.envpost.config;

import org.springframework.boot.EnvironmentPostProcessor;
import org.springframework.boot.SpringApplication;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;

import java.util.Map;

public class SimplePropEnvPost implements EnvironmentPostProcessor {

    static final String PROPERTY = "simple.app";
    static final String PROP_SRC_NAME = "simpleAppMsgDefault";

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment env, SpringApplication app){
        if (!env.getPropertySources().contains(PROP_SRC_NAME)){

            env.getPropertySources()
                    .addLast(new MapPropertySource(PROP_SRC_NAME,
                            Map.of(PROPERTY,"default")));
        }
    }
}
