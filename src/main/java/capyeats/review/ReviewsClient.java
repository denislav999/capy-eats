package capyeats.review;


import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

import java.util.List;
import java.util.UUID;

@FeignClient(name = "reviews-service", url = "${reviews.service.url}")
public interface ReviewsClient {

    @GetMapping("/users/{authorId}/reviews")
    List<ReviewResponse> getReviewsByAuthor(@PathVariable("authorId") UUID authorId);
}
