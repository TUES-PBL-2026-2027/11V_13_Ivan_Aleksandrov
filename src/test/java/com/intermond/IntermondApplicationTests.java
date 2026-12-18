package com.intermond;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

@Import(TestcontainersConfiguration.class)
@SpringBootTest(properties = {"CLIENT_ID=test-client", "CLIENT_SECRET=test-secret", "TENANT_ID=test-tenant"})
class IntermondApplicationTests {

	@Test
	void contextLoads_withMigratedSchemaMatchingTheEntities() {
	}

}
