package capyeats.kitchen.service;

import capyeats.kitchen.service.KitchenService.KitchenCard;

import java.util.Comparator;
import java.util.List;

public enum KitchenSort {
    TOP_RATED("top-rated"),
    FREE_DELIVERY("free-delivery"),
    NEWEST("newest");

    private static final Comparator<KitchenCard> NEWEST_FIRST = Comparator
            .comparing(KitchenCard::createdAt, Comparator.reverseOrder())
            .thenComparing(KitchenCard::id);

    private final String slug;

    KitchenSort(String slug) {
        this.slug = slug;
    }

    public String slug() {
        return slug;
    }

    public static KitchenSort fromParam(String slug) {
        return switch (slug) {
            case "free-delivery" -> FREE_DELIVERY;
            case "newest" -> NEWEST;
            default -> TOP_RATED;
        };
    }

    public List<KitchenCard> order(List<KitchenCard> kitchens) {
        Comparator<KitchenCard> order = switch (this) {
            case TOP_RATED -> Comparator.comparing(KitchenCard::averageRating,
                    Comparator.nullsLast(Comparator.reverseOrder())).thenComparing(NEWEST_FIRST);
            case FREE_DELIVERY, NEWEST -> NEWEST_FIRST;
        };
        var visibleKitchens = kitchens.stream();
        if (this == FREE_DELIVERY) {
            visibleKitchens = visibleKitchens.filter(KitchenCard::hasFreeDelivery);
        }
        return visibleKitchens.sorted(order).toList();
    }
}
