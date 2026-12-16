package com.locator.navigation.provider;

import com.locator.common.error.LocatorException;
import com.locator.navigation.config.NavigationProperties;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Component
public class NavigationProviderRegistry {

    private final Map<String, NavigationProvider> providersById;
    private final NavigationProperties properties;

    public NavigationProviderRegistry(List<NavigationProvider> providers, NavigationProperties properties) {
        this.providersById = providers.stream()
                .collect(Collectors.toMap(p -> p.providerId().toLowerCase(), Function.identity()));
        this.properties = properties;
    }

    public NavigationProvider resolveActiveProvider() {
        String configured = properties.provider() == null || properties.provider().isBlank()
                ? "mock"
                : properties.provider().trim().toLowerCase();
        NavigationProvider provider = providersById.get(configured);
        if (provider == null) {
            throw LocatorException.badRequest(
                    "NAVIGATION_UNSUPPORTED_PROVIDER",
                    "Unsupported navigation provider configured: " + configured
            );
        }
        return provider;
    }
}
