package capyeats.kitchen.scheduling;

import capyeats.kitchen.service.KitchenService;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class FeaturedKitchenRefreshJob {
    private final KitchenService kitchenService;

    public FeaturedKitchenRefreshJob(KitchenService kitchenService) {
        this.kitchenService = kitchenService;
    }

    @Scheduled(fixedDelayString = "${kitchens.featured.refresh-delay:PT5M}",
            initialDelayString = "${kitchens.featured.refresh-delay:PT5M}")
    @CacheEvict(cacheNames = KitchenService.FEATURED_KITCHENS_CACHE, beforeInvocation = true)
    public void refresh() {
        kitchenService.getNewestKitchens();
    }
}
