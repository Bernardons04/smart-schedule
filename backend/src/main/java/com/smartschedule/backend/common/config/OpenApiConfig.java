package com.smartschedule.backend.common.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI smartScheduleOpenAPI() {
        return new OpenAPI()
            .info(new Info()
                .title("SmartSchedule API")
                .description("REST API for the SmartSchedule online scheduling platform")
                .version("v1")
                .contact(new Contact()
                    .name("SmartSchedule Team")));
    }
}
