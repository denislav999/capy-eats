package capyeats.review;

import capyeats.kitchen.service.KitchenService;
import capyeats.user.service.UserService;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class KitchenReviewService {
    private final ReviewsClient reviewsClient;
    private final UserService userService;

    public KitchenReviewService(ReviewsClient reviewsClient, UserService userService) {
        this.reviewsClient = reviewsClient;
        this.userService = userService;
    }

    public List<KitchenReviewView> getReviewsForKitchen(UUID kitchenId) {
        List<ReviewResponse> reviews = reviewsClient.getReviewsForKitchen(kitchenId);
        if (reviews.isEmpty()) {
            return List.of();
        }

        List<UUID> authorIds = reviews.stream()
                .map(ReviewResponse::authorId)
                .distinct()
                .toList();
        Map<UUID, String> usernames = userService.getUsernames(authorIds);

        return reviews.stream()
                .map(review -> new KitchenReviewView(
                        review.id(),
                        usernames.getOrDefault(review.authorId(), "Customer"),
                        review.rating(),
                        review.comment()
                ))
                .toList();
    }

    @CacheEvict(cacheNames = KitchenService.KITCHEN_LISTING_CACHE, allEntries = true)
    public void createReview(UUID kitchenId, UUID authorId, int rating, String comment) {
        reviewsClient.createReview(kitchenId, new ReviewsClient.CreateReviewRequest(authorId, rating, comment));
    }

    @CacheEvict(cacheNames = KitchenService.KITCHEN_LISTING_CACHE, allEntries = true)
    public void deleteReviewByKitchen(UUID kitchenId, UUID reviewId) {
        reviewsClient.deleteReviewByKitchen(kitchenId, reviewId);
    }

    public record KitchenReviewView(UUID id, String authorName, int rating, String comment) {
    }
}
