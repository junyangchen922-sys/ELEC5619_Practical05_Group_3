package com.elec5619.tripplanner.config;

import org.springframework.cache.annotation.EnableCaching;
import org.springframework.context.annotation.Configuration;

/**
 * Enables the cache abstraction.
 *
 * Kept out of the application class deliberately: Spring Boot 4 test slices scan
 * the application class and fail when they find @EnableCaching without a
 * CacheManager in the slice's context. The cache store itself is configured in
 * application.properties.
 */
@Configuration
@EnableCaching
public class CacheConfig {
}
