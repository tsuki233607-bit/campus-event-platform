package com.campus.event;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

import java.time.Clock;
import java.time.ZoneId;

@SpringBootApplication
public class CampusEventApplication {

    public static final ZoneId APP_ZONE = ZoneId.of("Asia/Shanghai");

    public static void main(String[] args) {
        SpringApplication.run(CampusEventApplication.class, args);
    }

    @Bean
    public Clock clock() {
        return Clock.system(APP_ZONE);
    }
}
