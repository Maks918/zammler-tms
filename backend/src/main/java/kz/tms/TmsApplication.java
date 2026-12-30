package kz.tms;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.security.servlet.UserDetailsServiceAutoConfiguration;

/** Login is handled by kz.tms.auth, so the default in-memory user of Spring Boot is switched off. */
@SpringBootApplication(exclude = UserDetailsServiceAutoConfiguration.class)
public class TmsApplication {

    public static void main(String[] args) {
        SpringApplication.run(TmsApplication.class, args);
    }
}
