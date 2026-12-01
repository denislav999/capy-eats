package capyeats.kitchen.scheduling;

import capyeats.kitchen.service.KitchenService;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class KitchenListingRefreshJob {
    private final KitchenService kitchenService;

    public KitchenListingRefreshJob(KitchenService kitchenService) {
        this.kitchenService = kitchenService;
    }

    @Scheduled(fixedDelayString = "${kitchens.featured.refresh-delay:PT5M}",
            initialDelayString = "${kitchens.featured.refresh-delay:PT5M}")
    @CacheEvict(cacheNames = KitchenService.KITCHEN_LISTING_CACHE, beforeInvocation = true)
    public void refresh() {
        kitchenService.getKitchenListing();
    }
}
