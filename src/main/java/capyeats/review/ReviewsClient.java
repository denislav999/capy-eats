package capyeats.review;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;

import java.util.List;
import java.util.UUID;

@FeignClient(name = "reviews-service", url = "${reviews.service.url}")
public interface ReviewsClient {

    @GetMapping("/users/{authorId}/reviews")
    List<ReviewResponse> getReviewsByAuthor(@PathVariable("authorId") UUID authorId);

    @GetMapping("/kitchens/{kitchenId}/reviews")
    List<ReviewResponse> getReviewsForKitchen(@PathVariable("kitchenId") UUID kitchenId);

    @GetMapping("/reviews/ratings")
    List<KitchenRatingSummary> getKitchenRatings();

    @PostMapping(value = "/kitchens/{kitchenId}/reviews", consumes = MediaType.APPLICATION_JSON_VALUE)
    void createReview(@PathVariable("kitchenId") UUID kitchenId, @RequestBody CreateReviewRequest request);

    @PutMapping(value = "/users/{authorId}/reviews/{reviewId}", consumes = MediaType.APPLICATION_JSON_VALUE)
    void updateReview(@PathVariable("authorId") UUID authorId, @PathVariable("reviewId") UUID reviewId,
                      @RequestBody UpdateReviewRequest request);

    @DeleteMapping("/users/{authorId}/reviews/{reviewId}")
    void deleteReviewByAuthor(@PathVariable("authorId") UUID authorId, @PathVariable("reviewId") UUID reviewId);

    @DeleteMapping("/kitchens/{kitchenId}/reviews/{reviewId}")
    void deleteReviewByKitchen(@PathVariable("kitchenId") UUID kitchenId, @PathVariable("reviewId") UUID reviewId);

    record CreateReviewRequest(UUID authorId, int rating, String comment) {
    }

    record UpdateReviewRequest(int rating, String comment) {
    }
}
