package com.codequest;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableAsync;

@SpringBootApplication
@EnableAsync
public class CodeQuestApplication {
    public static void main(String[] args) {
        SpringApplication.run(CodeQuestApplication.class, args);
    }
}
