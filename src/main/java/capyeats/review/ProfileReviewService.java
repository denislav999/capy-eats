package capyeats.review;

import capyeats.kitchen.service.KitchenService;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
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
                .map(review -> new MyReviewView(
                        review.id(),
                        kitchenNames.getOrDefault(review.kitchenId(), "Former kitchen"),
                        review.rating(),
                        review.comment()
                ))
                .toList();
    }

    public record MyReviewView(UUID id, String kitchenName, int rating, String comment) {
    }
}
