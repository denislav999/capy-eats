package capyeats.kitchen.scheduling;

import capyeats.kitchen.model.Kitchen;
import capyeats.kitchen.repository.KitchenRepository;
import capyeats.kitchen.service.KitchenService;
import capyeats.review.ReviewsClient;
import capyeats.user.service.UserService;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class KitchenListingRefreshJobTest {

    @Test
    void refreshReplacesTheCachedListing() {
        KitchenRepository kitchens = mock(KitchenRepository.class);
        ReviewsClient reviews = mock(ReviewsClient.class);
        Kitchen first = Kitchen.builder().name("Original name").build();
        Kitchen updated = Kitchen.builder().name("Updated name").build();
        UUID kitchenId = UUID.randomUUID();
        ReflectionTestUtils.setField(first, "id", kitchenId);
        ReflectionTestUtils.setField(updated, "id", kitchenId);
        when(kitchens.findAll()).thenReturn(List.of(first), List.of(updated));
        when(reviews.getKitchenRatings()).thenReturn(List.of());

        try (var context = new AnnotationConfigApplicationContext()) {
            context.register(CacheConfiguration.class, KitchenService.class, KitchenListingRefreshJob.class);
            context.registerBean(KitchenRepository.class, () -> kitchens);
            context.registerBean(ReviewsClient.class, () -> reviews);
            context.registerBean(UserService.class, () -> mock(UserService.class));
            context.refresh();
            var service = context.getBean(KitchenService.class);

            var original = service.getKitchenListing();
            assertThat(original.kitchens()).extracting(KitchenService.KitchenCard::name).containsExactly("Original name");
            assertThat(service.getKitchenListing()).isSameAs(original);
            verify(kitchens).findAll();

            context.getBean(KitchenListingRefreshJob.class).refresh();

            assertThat(service.getKitchenListing().kitchens()).extracting(KitchenService.KitchenCard::name)
                    .containsExactly("Updated name");
            verify(kitchens, times(2)).findAll();
        }
    }

    @TestConfiguration(proxyBeanMethods = false)
    @EnableCaching
    static class CacheConfiguration {
        @Bean
        CacheManager cacheManager() {
            return new ConcurrentMapCacheManager(KitchenService.KITCHEN_LISTING_CACHE);
        }
    }
}
