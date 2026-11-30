package app.kaaj;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

// @EnableAsync: @ApplicationModuleListener runs slow work (AI calls) on its own thread after the commit.
// @EnableScheduling: daily jobs, for example the expiry of job seekers' documents (M1-1).
@SpringBootApplication
@EnableAsync
@EnableScheduling
public class KaajApplication {

    public static void main(String[] args) {
        SpringApplication.run(KaajApplication.class, args);
    }
}
