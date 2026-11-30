package capyeats.review;

import java.time.Instant;
import java.util.UUID;

public record ReviewResponse(
        UUID id,
        UUID kitchenId,
        UUID authorId,
        int rating,
        String comment,
        Instant createdAt,
        Instant updatedAt
) {
}