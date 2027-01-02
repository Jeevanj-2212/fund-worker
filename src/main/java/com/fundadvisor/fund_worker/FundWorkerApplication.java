package com.fundadvisor.fund_worker;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
// Binds @ConfigurationProperties records (CorpusProperties) without naming each one.
@ConfigurationPropertiesScan
public class FundWorkerApplication {

	public static void main(String[] args) {
		SpringApplication.run(FundWorkerApplication.class, args);
	}

}
