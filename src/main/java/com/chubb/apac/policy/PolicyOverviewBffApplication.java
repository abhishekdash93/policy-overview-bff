package com.chubb.apac.policy;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration;

/**
 * Entry point of the Policy Overview BFF.
 *
 * <p>The datasource auto-configuration is excluded until phase 3 adds SQL Server and Liquibase,
 * so the application (and its health endpoint) can start without a database.
 */
@SpringBootApplication(exclude = DataSourceAutoConfiguration.class)
public class PolicyOverviewBffApplication {

    public static void main(String[] args) {
        SpringApplication.run(PolicyOverviewBffApplication.class, args);
    }
}
