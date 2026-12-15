package com.roomscanner.cp;

import org.springframework.boot.SpringApplication;

/** Runs the app against a throwaway Postgres instead of infra/: handy when the compose stack isn't up. */
public class TestCpBackendApplication {

    public static void main(String[] args) {
        SpringApplication.from(CpBackendApplication::main).with(TestcontainersConfiguration.class).run(args);
    }
}
