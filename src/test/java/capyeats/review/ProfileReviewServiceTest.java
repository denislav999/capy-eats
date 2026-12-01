package capyeats.review;

import capyeats.kitchen.service.KitchenService;
import capyeats.review.ProfileReviewService.MyReviewView;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProfileReviewServiceTest {

    private final UUID authorId = UUID.randomUUID();
    private final UUID kitchenId = UUID.randomUUID();

    @Mock
    private ReviewsClient client;

    @Mock
    private KitchenService kitchens;

    private ProfileReviewService service;

    @BeforeEach
    void setUp() {
        service = new ProfileReviewService(client, kitchens);
    }

    @Test
    void countsOnlyReviewsFetchedForTheCurrentAuthor() {
        when(client.getReviewsByAuthor(authorId)).thenReturn(List.of(review(kitchenId), review(kitchenId)));

        assertThat(service.countReviews(authorId)).isEqualTo(2);
        verifyNoInteractions(kitchens);
    }

    @Test
    void skipsKitchenLookupForAnEmptyReviewList() {
        when(client.getReviewsByAuthor(authorId)).thenReturn(List.of());

        assertThat(service.getMyReviews(authorId)).isEmpty();
        verifyNoInteractions(kitchens);
    }

    @Test
    void resolvesDistinctKitchenNamesAndPreservesReviewsOfFormerKitchens() {
        UUID missingKitchenId = UUID.randomUUID();
        var first = review(kitchenId);
        var second = review(missingKitchenId);
        var third = review(kitchenId);
        when(client.getReviewsByAuthor(authorId)).thenReturn(List.of(first, second, third));
        when(kitchens.getKitchenNames(List.of(kitchenId, missingKitchenId))).thenReturn(Map.of(kitchenId, "Bowl Room"));

        assertThat(service.getMyReviews(authorId)).containsExactly(
                new MyReviewView(first.id(), "Bowl Room", 4, "Good"),
                new MyReviewView(second.id(), "Former kitchen", 4, "Good"),
                new MyReviewView(third.id(), "Bowl Room", 4, "Good"));
    }

    @Test
    void findsTheRequestedReviewInTheAuthorsList() {
        var review = review(kitchenId);
        when(client.getReviewsByAuthor(authorId)).thenReturn(List.of(review(UUID.randomUUID()), review));
        when(kitchens.getKitchenNames(List.of(kitchenId))).thenReturn(Map.of(kitchenId, "Bowl Room"));

        assertThat(service.findReview(authorId, review.id()))
                .contains(new MyReviewView(review.id(), "Bowl Room", 4, "Good"));
        assertThat(service.findReview(authorId, UUID.randomUUID())).isEmpty();
        verify(kitchens).getKitchenNames(List.of(kitchenId));
    }

    @Test
    void sendsAuthorScopedReviewChangesToTheReviewsService() {
        UUID reviewId = UUID.randomUUID();

        service.updateReview(authorId, reviewId, 5, "Excellent");
        service.deleteReview(authorId, reviewId);

        verify(client).updateReview(authorId, reviewId, new ReviewsClient.UpdateReviewRequest(5, "Excellent"));
        verify(client).deleteReviewByAuthor(authorId, reviewId);
    }

    private ReviewResponse review(UUID kitchen) {
        return new ReviewResponse(UUID.randomUUID(), kitchen, authorId, 4, "Good", Instant.EPOCH, Instant.EPOCH);
    }
}
