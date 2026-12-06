package com.tedri.assetmanager.config;

import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.databind.JsonSerializer;
import com.fasterxml.jackson.databind.SerializerProvider;
import org.springframework.boot.autoconfigure.jackson.Jackson2ObjectMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.io.IOException;

@Configuration
public class JacksonConfig {
    private static final JsonSerializer<Long> LONG_SERIALIZER = new JsonSerializer<>() {
        @Override
        public void serialize(Long value, JsonGenerator generator, SerializerProvider provider) throws IOException {
            generator.writeString(value.toString());
        }
    };

    @Bean
    public Jackson2ObjectMapperBuilderCustomizer longIdAsString() {
        return builder -> builder
                .serializerByType(Long.class, LONG_SERIALIZER)
                .serializerByType(long.class, LONG_SERIALIZER);
    }
}
