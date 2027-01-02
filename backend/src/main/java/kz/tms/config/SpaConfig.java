package kz.tms.config;

import org.springframework.boot.autoconfigure.web.WebProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.util.StringUtils;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.servlet.resource.PathResourceResolver;

import java.io.IOException;
import java.time.Duration;
import java.util.Arrays;

/**
 * Gives the built SPA from classpath:/static, which only the cloud image has (root Dockerfile).
 * In development and docker compose the folder is absent and these paths are answered with 404.
 */
@Configuration
public class SpaConfig implements WebMvcConfigurer {

    private final String[] locations;

    public SpaConfig(WebProperties properties) {
        this.locations = properties.getResources().getStaticLocations();
    }

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        // File names contain a content hash. Private: the response may carry the CSRF cookie
        registry.addResourceHandler("/assets/**")
                .addResourceLocations(assets(locations))
                .setCacheControl(CacheControl.maxAge(Duration.ofDays(365)).cachePrivate().immutable());
        registry.addResourceHandler("/**")
                .addResourceLocations(locations)
                .setCacheControl(CacheControl.noCache())
                // No cache of lookups: anyone can request any number of different paths
                .resourceChain(false)
                .addResolver(new SpaResolver());
    }

    private static String[] assets(String[] locations) {
        return StringUtils.toStringArray(Arrays.stream(locations)
                .map(location -> StringUtils.applyRelativePath(location, "assets/")).toList());
    }

    /** An existing file, or index.html for the pages of the SPA router (/courier, /track/...). */
    private static class SpaResolver extends PathResourceResolver {

        @Override
        protected Resource getResource(String path, Resource location) throws IOException {
            Resource file = super.getResource(path, location);
            return file != null || !isPage(path) ? file : super.getResource("index.html", location);
        }

        private static boolean isPage(String path) {
            return !path.equals("api") && !path.startsWith("api/")
                    && StringUtils.getFilenameExtension(path) == null;
        }
    }
}
