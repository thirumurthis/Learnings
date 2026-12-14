package com.envpostproc.envpost;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(properties = "simple.app=override")
class EnvpostApplicationTests {

	@Test
	void contextLoads() {
	}

}
