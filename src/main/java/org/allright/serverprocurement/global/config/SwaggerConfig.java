package org.allright.serverprocurement.global.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class SwaggerConfig {

    @Bean
    public OpenAPI procurementOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("현대 파츠 ERP 입고 API")
                        .version("v1"));
    }
}
