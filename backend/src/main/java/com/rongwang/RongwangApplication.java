package com.rongwang;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class RongwangApplication {

    public static void main(String[] args) {
        SpringApplication.run(RongwangApplication.class, args);
    }
}
