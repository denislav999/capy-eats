package capyeats.web;

import capyeats.kitchen.model.Kitchen;
import capyeats.kitchen.repository.KitchenRepository;
import capyeats.review.ReviewResponse;
import capyeats.review.ReviewsClient;
import capyeats.user.model.UserRole;
import capyeats.web.dto.WriteReviewRequest;
import feign.FeignException;
import feign.Request;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class ProfileReviewsHttpTest extends CapyEatsHttpTest {

    @Autowired
    KitchenRepository kitchens;

    @Test
    void displaysReviewWithCurrentKitchenNameAndPrefillsEditForm() throws Exception {
        var customer = account("customer1", UserRole.USER);
        var owner = account("testowner", UserRole.KITCHEN_OWNER);
        var kitchen = kitchens.saveAndFlush(Kitchen.builder().name("Current Kitchen").owner(owner).build());
        var reviewId = UUID.randomUUID();
        var now = Instant.now();
        when(reviewsClient.getReviewsByAuthor(customer.getId())).thenReturn(List.of(
                new ReviewResponse(reviewId, kitchen.getId(), customer.getId(), 5, "Tasty", now, now)));

        var signedIn = user(principal(customer));
        mvc.perform(get("/profile/reviews").with(signedIn))
                .andExpect(view().name("profile-reviews"))
                .andExpect(content().string(containsString("Current Kitchen")))
                .andExpect(content().string(containsString("Tasty")));
        mvc.perform(get("/profile/reviews/{id}/edit", reviewId).with(signedIn))
                .andExpect(view().name("review-form"))
                .andExpect(model().attribute("reviewForm", new WriteReviewRequest(5, "Tasty")));
    }

    @Test
    void scopesUpdatesAndDeletesToTheSignedInAuthor() throws Exception {
        var customer = account("customer1", UserRole.USER);
        var signedIn = user(principal(customer));
        UUID reviewId = UUID.randomUUID();
        String otherAuthorId = UUID.randomUUID().toString();
        mvc.perform(post("/profile/reviews/{id}", reviewId).with(signedIn).with(csrf())
                        .param("authorId", otherAuthorId).param("rating", "4").param("comment", "Updated"))
                .andExpect(redirectedUrl("/profile/reviews"))
                .andExpect(flash().attribute("reviewMessage", "Review updated."));
        verify(reviewsClient).updateReview(customer.getId(), reviewId, new ReviewsClient.UpdateReviewRequest(4, "Updated"));

        mvc.perform(post("/profile/reviews/{id}/delete", reviewId).with(signedIn).with(csrf())
                        .param("authorId", otherAuthorId))
                .andExpect(redirectedUrl("/profile/reviews"))
                .andExpect(flash().attribute("reviewMessage", "Review deleted."));
        verify(reviewsClient).deleteReviewByAuthor(customer.getId(), reviewId);
    }

    @Test
    void showsValidationErrorsWithoutCallingTheReviewService() throws Exception {
        var customer = account("customer1", UserRole.USER);
        UUID reviewId = UUID.randomUUID();
        mvc.perform(post("/profile/reviews/{id}", reviewId).with(user(principal(customer))).with(csrf())
                        .param("rating", "0").param("comment", "Draft"))
                .andExpect(view().name("review-form"))
                .andExpect(model().attribute("reviewId", reviewId))
                .andExpect(model().attribute("reviewError", "Choose a rating from 1 to 5."));
        verifyNoInteractions(reviewsClient);
    }

    @Test
    void distinguishesUnavailableReviewsFromAnOutage() throws Exception {
        var customer = account("customer1", UserRole.USER);
        var signedIn = user(principal(customer));
        UUID reviewId = UUID.randomUUID();

        mvc.perform(get("/profile/reviews/{id}/edit", reviewId).with(signedIn))
                .andExpect(redirectedUrl("/profile/reviews"))
                .andExpect(flash().attribute("reviewError", "This review is no longer available."));

        when(reviewsClient.getReviewsByAuthor(customer.getId())).thenThrow(unavailable());
        mvc.perform(get("/profile/reviews").with(signedIn))
                .andExpect(model().attribute("reviewError", "Could not load your reviews. Try again later."));
        mvc.perform(get("/profile").with(signedIn))
                .andExpect(model().attribute("totalReviews", "Unavailable"));
    }

    private FeignException unavailable() {
        var request = Request.create(Request.HttpMethod.GET, "http://reviews.invalid", Map.of(), (Request.Body) null, null);
        return new FeignException.ServiceUnavailable("Reviews unavailable", request, null, Map.of());
    }
}
