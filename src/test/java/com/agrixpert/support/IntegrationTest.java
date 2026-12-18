package com.agrixpert.support;

import com.agrixpert.media.internal.FakeObjectStorage;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

/** Full application context on a Testcontainers PostgreSQL, with S3 replaced by an in-memory fake. */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@SpringBootTest(properties = { "agrixpert.otp.fixed-code=111111",
		"agrixpert.otp.fixed-code-numbers=+919999900001" })
@Import({ TestcontainersConfiguration.class, FakeObjectStorage.Config.class, TestUsers.class })
public @interface IntegrationTest {
}
