package com.studymatch.studymatch;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;

import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
class DataSeederProfileTest {

    @Autowired
    private ApplicationContext context;

    @Test
    @DisplayName("the seed is not loaded without the dev profile, so it never runs in tests or production")
    void seederOnlyExistsInDevProfile() {
        assertTrue(context.getBeansOfType(DataSeeder.class).isEmpty());
    }
}
