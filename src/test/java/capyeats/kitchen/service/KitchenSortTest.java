package capyeats.kitchen.service;

import capyeats.kitchen.service.KitchenService.KitchenCard;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class KitchenSortTest {

    @Test
    void sortsByRatingThenByNewestAndLeavesUnratedKitchensLast() {
        KitchenCard older = kitchen(1, 10, 4.5, null);
        KitchenCard newer = kitchen(2, 20, 4.5, null);
        KitchenCard top = kitchen(3, 5, 5.0, null);
        KitchenCard unrated = kitchen(4, 99, null, null);

        assertThat(KitchenSort.TOP_RATED.order(List.of(unrated, older, newer, top)))
                .containsExactly(top, newer, older, unrated);
    }

    @Test
    void freeDeliveryIncludesZeroAndUnsetFeesButExcludesPaidDelivery() {
        KitchenCard noFee = kitchen(1, 10, 4.0, null);
        KitchenCard zeroFee = kitchen(2, 20, null, BigDecimal.ZERO);
        KitchenCard paid = kitchen(3, 30, 5.0, new BigDecimal("2.00"));

        assertThat(KitchenSort.FREE_DELIVERY.order(List.of(noFee, zeroFee, paid))).containsExactly(zeroFee, noFee);
        assertThat(KitchenSort.NEWEST.order(List.of(noFee, zeroFee, paid))).containsExactly(paid, zeroFee, noFee);
    }

    @Test
    void fallsBackToTopRatedForAnUnrecognizedSortParameter() {
        assertThat(KitchenSort.fromParam("top-rated")).isEqualTo(KitchenSort.TOP_RATED);
        assertThat(KitchenSort.fromParam("free-delivery")).isEqualTo(KitchenSort.FREE_DELIVERY);
        assertThat(KitchenSort.fromParam("newest")).isEqualTo(KitchenSort.NEWEST);
        assertThat(KitchenSort.fromParam("unexpected").slug()).isEqualTo("top-rated");
    }

    private static KitchenCard kitchen(int id, long createdAt, Double rating, BigDecimal fee) {
        return new KitchenCard(new UUID(0, id), "Kitchen " + id, true, 20, fee,
                Instant.ofEpochSecond(createdAt), rating, rating == null ? 0 : 1);
    }
}
