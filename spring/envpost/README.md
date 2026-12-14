### Using EnvironmentPostProcessor to set default property

In this blog have sample Spring Boot code that uses the EnvironmentPostProcessor to set the configuration to default if not provided

Recently had to work on such requirement, where when the Spring Application starts it should set a default value on a property, but it should be overridden via env variable or application configuration.

To demonstrate this the property used will be set in Spring bean and displayed via a REST end-point.

The simple pom.xml

```xml
<?xml version="1.0" encoding="UTF-8"?>
<project xmlns="http://maven.apache.org/POM/4.0.0" xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
	xsi:schemaLocation="http://maven.apache.org/POM/4.0.0 https://maven.apache.org/xsd/maven-4.0.0.xsd">
	<modelVersion>4.0.0</modelVersion>
	<parent>
		<groupId>org.springframework.boot</groupId>
		<artifactId>spring-boot-starter-parent</artifactId>
		<version>4.2.0</version>
		<relativePath/>
	</parent>
	<groupId>com.envpostproc</groupId>
	<artifactId>envpost</artifactId>
	<version>1.0.0-SNAPSHOT</version>
	<name/>
	<description/>
	<url/>
	<licenses> <license/> </licenses>
	<developers> <developer/> </developers>
	<scm> <connection/> <developerConnection/> <tag/> <url/> </scm>
	<properties>
		<java.version>27</java.version>
	</properties>
	<dependencies>
		<dependency>
			<groupId>org.springframework.boot</groupId>
			<artifactId>spring-boot-starter-webmvc</artifactId>
		</dependency>
        <dependency>
			<groupId>org.springframework.boot</groupId>
			<artifactId>spring-boot-starter-webmvc-test</artifactId>
			<scope>test</scope>
		</dependency>
	</dependencies>

	<build>
		<plugins>
			<plugin>
				<groupId>org.springframework.boot</groupId>
				<artifactId>spring-boot-maven-plugin</artifactId>
			</plugin>
		</plugins>
	</build>
</project>
```

The entrypoint of Spring Boot application

```java
package com.envpostproc.envpost;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class EnvpostApplication {

	static void main(String[] args) {
		SpringApplication.run(EnvpostApplication.class, args);
	}
}
```

The interface that used to create the Bean with property value

```java
package com.envpostproc.envpost.config;

public interface PropTest {
     String getMessage();
}
```

The implementation for the property class to return the property string

```java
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
```

The configuration with Spring Beans created and loaded to context. When the application loads only one bean will be loaded to the context.
 - If the property `simple.app` value 
   - is `default` then the bean is created via `message()` method.
   - is other than `default` string then the bean is created via `messageIfValueNotDefaultWithExpr()` method.
   - the `messageIfBeanMissing()` will not mostly used to create the bean since beans will be created to the context by above two methods. 

```java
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
```

The actual default values is added to the context by implementing the EnvironmentPostProcessor class.

This class with the package should be defined in the `spring.factories`

```java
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
```

The `resources/META-INF/spring.factories` defined with EnvironemntPostProcessor implementation class like below.

This is necessary since when the Spring Boot classloader loads the class will read the spring.factories and reads the class.
Since the PropertySource addLast() method is used, the default properties will be used at the last of the lifecycle of the spring context.

```java
org.springframework.boot.EnvironmentPostProcessor=com.envpostproc.envpost.config.SimplePropEnvPost
```

The REST Controller code is below which displays the property value.

```java
package com.envpostproc.envpost.controller;

import com.envpostproc.envpost.config.PropTest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/app")
public class PropController {

    private final PropTest propTest;

    public PropController(PropTest propTest) {
        this.propTest = propTest;
    }

    @GetMapping("/msg")
    public String getMsg(){
        return propTest.getMessage();
    }
}
```

The outputs of running the code and executing with and without overriding the property.

Without defining `simple.app` in the application

```shell
mvn spring-boot:run
```

The output with curl command 

```shell
curl http://localhost:8080/app/msg
[default]
```

With environment SIMPLE_APP=fromEnv to the application

Below is the command to start the application

```shell
SIMPLE_APP=fromEnv mvn spring-boot:run
```

```shell
curl http://localhost:8080/app/msg
[fromEnv]
```

application.yaml doesn't have any special configuration

```yaml
spring:
  application:
    name: envpost
```

In Spring Boot application when the opentelemetry starter is added to Spring application pom.xml or class path, the metrics are exported to default endpoint by default. This approach was used to set the property configuration to false but can be overridden by environment variable or configuration.
