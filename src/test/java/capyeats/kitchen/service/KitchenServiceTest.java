package capyeats.kitchen.service;

import capyeats.kitchen.exception.KitchenNotFoundException;
import capyeats.kitchen.model.Kitchen;
import capyeats.kitchen.repository.KitchenRepository;
import capyeats.review.KitchenRatingSummary;
import capyeats.review.ReviewsClient;
import capyeats.user.model.User;
import capyeats.user.model.UserRole;
import capyeats.user.service.UserService;
import capyeats.web.dto.KitchenOwnerRequest;
import capyeats.web.dto.KitchenSettingsRequest;
import capyeats.web.dto.RegisterUserRequest;
import feign.FeignException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class KitchenServiceTest {

    @Mock
    private UserService userService;

    @Mock
    private KitchenRepository kitchens;

    @Mock
    private ReviewsClient reviews;

    private KitchenService service;

    @BeforeEach
    void setUp() {
        service = new KitchenService(userService, kitchens, reviews);
    }

    @Test
    void registersOwnerAndPersistsTheirKitchen() {
        User owner = User.builder().username("bowl-owner").build();
        when(userService.register(any(RegisterUserRequest.class), eq(UserRole.KITCHEN_OWNER))).thenReturn(owner);
        var request = new KitchenOwnerRequest("bowl-owner", "Bowl Room", "owner@example.com", "passphrase");

        service.registerKitchenOwner(request);

        var registration = ArgumentCaptor.forClass(RegisterUserRequest.class);
        verify(userService).register(registration.capture(), eq(UserRole.KITCHEN_OWNER));
        assertThat(registration.getValue().getUsername()).isEqualTo(request.getUsername());
        assertThat(registration.getValue().getEmail()).isEqualTo(request.getEmail());
        assertThat(registration.getValue().getPassword()).isEqualTo(request.getPassword());
        var savedKitchen = ArgumentCaptor.forClass(Kitchen.class);
        verify(kitchens).saveAndFlush(savedKitchen.capture());
        assertThat(savedKitchen.getValue().getOwner()).isSameAs(owner);
        assertThat(savedKitchen.getValue().getName()).isEqualTo("Bowl Room");
    }

    @Test
    void allowsAnOwnerToKeepTheirNameButRejectsAnotherOwnersName() {
        UUID ownerId = UUID.randomUUID();
        User owner = User.builder().build();
        ReflectionTestUtils.setField(owner, "id", ownerId);
        Kitchen kitchen = Kitchen.builder().name("Bowl Room").owner(owner).build();
        when(kitchens.findByName("Bowl Room")).thenReturn(Optional.of(kitchen));

        assertThat(service.existsKitchen("Bowl Room")).isTrue();
        assertThat(service.existsKitchenName("Bowl Room", ownerId)).isFalse();
        assertThat(service.existsKitchenName("Bowl Room", UUID.randomUUID())).isTrue();
        assertThat(service.existsKitchenName("New name", ownerId)).isFalse();
    }

    @Test
    void looksUpAKitchenByIdAndReportsMissingKitchens() {
        Kitchen kitchen = kitchen("Bowl Room");
        when(kitchens.findById(kitchen.getId())).thenReturn(Optional.of(kitchen));

        assertThat(service.getKitchenById(kitchen.getId())).isSameAs(kitchen);
        assertThatThrownBy(() -> service.getKitchenById(UUID.randomUUID()))
                .isInstanceOf(KitchenNotFoundException.class);
        assertThatThrownBy(() -> service.getKitchenByUserId(UUID.randomUUID()))
                .isInstanceOf(KitchenNotFoundException.class);
    }

    @Test
    void savesDeliverySettingsAndNormalizesText() {
        UUID ownerId = UUID.randomUUID();
        Kitchen kitchen = kitchen("Old name");
        when(kitchens.findByOwner_Id(ownerId)).thenReturn(Optional.of(kitchen));
        var request = new KitchenSettingsRequest("  Bowl Room ", "  Local bowls  ", 25, new BigDecimal("3.20"), true);

        service.updateSettings(ownerId, request);

        assertThat(kitchen.getName()).isEqualTo("Bowl Room");
        assertThat(kitchen.getDescription()).isEqualTo("Local bowls");
        assertThat(kitchen.getDeliveryTime()).isEqualTo(25);
        assertThat(kitchen.getDeliveryFee()).isEqualByComparingTo("3.20");
        assertThat(kitchen.isOpen()).isTrue();

        service.updateSettings(ownerId, new KitchenSettingsRequest("Bowl Room", " \t ", null, null, false));

        assertThat(kitchen.getDescription()).isNull();
        assertThat(kitchen.getDeliveryTime()).isNull();
        assertThat(kitchen.getDeliveryFee()).isNull();
        assertThat(kitchen.isOpen()).isFalse();
    }

    @Test
    void skipsTheReviewsCallWhenNoKitchensAreListed() {
        when(kitchens.findAll()).thenReturn(List.of());

        assertThat(service.getKitchenListing()).isEqualTo(new KitchenService.KitchenListing(List.of(), true));
        verifyNoInteractions(reviews);
    }

    @Test
    void addsRatingsToKnownKitchensAndIncludesUnratedKitchens() {
        Kitchen rated = kitchen("Bowl Room");
        Kitchen unrated = kitchen("Pasta Bar");
        when(kitchens.findAll()).thenReturn(List.of(rated, unrated));
        when(reviews.getKitchenRatings()).thenReturn(List.of(new KitchenRatingSummary(rated.getId(), 4.5, 2)));

        var listing = service.getKitchenListing();

        assertThat(listing.ratingsAvailable()).isTrue();
        assertThat(listing.kitchens()).extracting(KitchenService.KitchenCard::id)
                .containsExactly(rated.getId(), unrated.getId());
        assertThat(listing.kitchens().get(0).averageRating()).isEqualTo(4.5);
        assertThat(listing.kitchens().get(0).reviewCount()).isEqualTo(2);
        assertThat(listing.kitchens().get(1).averageRating()).isNull();
        assertThat(listing.kitchens().get(1).reviewCount()).isZero();
    }

    @Test
    void keepsKitchensVisibleWhenRatingsAreUnavailable() {
        Kitchen kitchen = kitchen("Bowl Room");
        when(kitchens.findAll()).thenReturn(List.of(kitchen));
        when(reviews.getKitchenRatings()).thenThrow(mock(FeignException.class));

        var listing = service.getKitchenListing();

        assertThat(listing.ratingsAvailable()).isFalse();
        assertThat(listing.kitchens()).singleElement().satisfies(card -> {
            assertThat(card.name()).isEqualTo("Bowl Room");
            assertThat(card.averageRating()).isNull();
        });
    }

    @Test
    void resolvesKnownKitchenNamesToTheirCurrentValues() {
        Kitchen kitchen = kitchen("Bowl Room");
        UUID missingId = UUID.randomUUID();
        List<UUID> ids = List.of(kitchen.getId(), missingId);
        when(kitchens.findAllById(ids)).thenReturn(List.of(kitchen));

        assertThat(service.getKitchenNames(ids)).containsOnlyKeys(kitchen.getId())
                .containsEntry(kitchen.getId(), "Bowl Room");
    }

    private static Kitchen kitchen(String name) {
        Kitchen kitchen = Kitchen.builder().name(name).build();
        ReflectionTestUtils.setField(kitchen, "id", UUID.randomUUID());
        return kitchen;
    }
}
