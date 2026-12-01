package capyeats.review;

import java.util.UUID;

public record KitchenRatingSummary(UUID kitchenId, double averageRating, long reviewCount) {
}
