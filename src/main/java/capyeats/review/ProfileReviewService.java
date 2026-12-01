package capyeats.review;

import capyeats.kitchen.service.KitchenService;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Service
public class ProfileReviewService {

    private final ReviewsClient reviewsClient;
    private final KitchenService kitchenService;

    public ProfileReviewService(ReviewsClient reviewsClient, KitchenService kitchenService) {
        this.reviewsClient = reviewsClient;
        this.kitchenService = kitchenService;
    }

    public int countReviews(UUID authorId) {
        return reviewsClient.getReviewsByAuthor(authorId).size();
    }

    public List<MyReviewView> getMyReviews(UUID authorId) {
        List<ReviewResponse> reviews = reviewsClient.getReviewsByAuthor(authorId);
        if (reviews.isEmpty()) {
            return List.of();
        }

        List<UUID> kitchenIds = reviews.stream()
                .map(ReviewResponse::kitchenId)
                .distinct()
                .toList();
        Map<UUID, String> kitchenNames = kitchenService.getKitchenNames(kitchenIds);

        return reviews.stream()
                .map(review -> toView(review, kitchenNames))
                .toList();
    }

    public Optional<MyReviewView> findReview(UUID authorId, UUID reviewId) {
        return reviewsClient.getReviewsByAuthor(authorId).stream()
                .filter(review -> review.id().equals(reviewId))
                .findFirst()
                .map(review -> toView(review, kitchenService.getKitchenNames(List.of(review.kitchenId()))));
    }

    @CacheEvict(cacheNames = KitchenService.KITCHEN_LISTING_CACHE, allEntries = true)
    public void updateReview(UUID authorId, UUID reviewId, int rating, String comment) {
        reviewsClient.updateReview(authorId, reviewId, new ReviewsClient.UpdateReviewRequest(rating, comment));
    }

    @CacheEvict(cacheNames = KitchenService.KITCHEN_LISTING_CACHE, allEntries = true)
    public void deleteReview(UUID authorId, UUID reviewId) {
        reviewsClient.deleteReviewByAuthor(authorId, reviewId);
    }

    private MyReviewView toView(ReviewResponse review, Map<UUID, String> kitchenNames) {
        return new MyReviewView(
                review.id(),
                kitchenNames.getOrDefault(review.kitchenId(), "Former kitchen"),
                review.rating(),
                review.comment()
        );
    }

    public record MyReviewView(UUID id, String kitchenName, int rating, String comment) {
    }
}
