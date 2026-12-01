package capyeats.review;

import capyeats.review.KitchenReviewService.KitchenReviewView;
import capyeats.user.service.UserService;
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
class KitchenReviewServiceTest {

    private final UUID kitchenId = UUID.randomUUID();
    private final UUID authorId = UUID.randomUUID();

    @Mock
    private ReviewsClient client;

    @Mock
    private UserService users;

    private KitchenReviewService service;

    @BeforeEach
    void setUp() {
        service = new KitchenReviewService(client, users);
    }

    @Test
    void skipsUsernameLookupForAnEmptyReviewList() {
        when(client.getReviewsForKitchen(kitchenId)).thenReturn(List.of());

        assertThat(service.getReviewsForKitchen(kitchenId)).isEmpty();
        verifyNoInteractions(users);
    }

    @Test
    void resolvesAuthorNamesOnceAndUsesAPlaceholderForUnknownAuthors() {
        UUID unknownAuthor = UUID.randomUUID();
        var first = review(authorId, 5, "Excellent");
        var second = review(unknownAuthor, 2, null);
        var third = review(authorId, 4, "Good");
        when(client.getReviewsForKitchen(kitchenId)).thenReturn(List.of(first, second, third));
        when(users.getUsernames(List.of(authorId, unknownAuthor))).thenReturn(Map.of(authorId, "customer-one"));

        assertThat(service.getReviewsForKitchen(kitchenId)).containsExactly(
                new KitchenReviewView(first.id(), "customer-one", 5, "Excellent"),
                new KitchenReviewView(second.id(), "Customer", 2, null),
                new KitchenReviewView(third.id(), "customer-one", 4, "Good"));
    }

    @Test
    void sendsKitchenScopedReviewChangesToTheReviewsService() {
        UUID reviewId = UUID.randomUUID();

        service.createReview(kitchenId, authorId, 5, "Excellent");
        service.deleteReviewByKitchen(kitchenId, reviewId);

        verify(client).createReview(kitchenId, new ReviewsClient.CreateReviewRequest(authorId, 5, "Excellent"));
        verify(client).deleteReviewByKitchen(kitchenId, reviewId);
    }

    private ReviewResponse review(UUID author, int rating, String comment) {
        return new ReviewResponse(UUID.randomUUID(), kitchenId, author, rating, comment, Instant.EPOCH, Instant.EPOCH);
    }
}
