package com.envpostproc.envpost.config;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class SimpleAppConfig {

    @Bean
    @ConditionalOnProperty(name = "simple.app", havingValue = "default", matchIfMissing = true)
    public PropTest message(@Value("${simple.app}") String msgProperty){
        return new PropTestImpl(msgProperty);
    }

    @Bean
    @ConditionalOnExpression("'${simple.app}' != 'default'")
    public PropTest messageIfValueNotDefaultWithExpr(@Value("${simple.app}") String msgProp) {
        return new PropTestImpl(msgProp);
    }

    @Bean
    @ConditionalOnMissingBean(PropTest.class)
    public PropTest messageIfBeanMissing(@Value("${simple.app}") String msgProp) {
        return new PropTestImpl(msgProp);
    }

}
