package com.syntheticexchange;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.info.Info;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@OpenAPIDefinition(info = @Info(
        title = "Consent-Aware FHIR Exchange Prototype",
        description = "Synthetic-only FHIR R4 exchange with patient consent enforcement",
        version = "1.0"
))
@SpringBootApplication
public class SyntheticExchangeApplication {
    public static void main(String[] args) {
        SpringApplication.run(SyntheticExchangeApplication.class, args);
    }
}
